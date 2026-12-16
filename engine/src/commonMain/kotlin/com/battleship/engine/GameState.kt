package com.battleship.engine

import kotlinx.serialization.Serializable

/** Estado nuevo tras una salva y los resultados que hay que mostrar o enviar al rival. */
data class Move(val state: GameState, val report: SalvoReport)

/**
 * Estado completo de una partida, inmutable y serializable.
 *
 * Solo se guarda la configuración, las flotas conocidas por este dispositivo, quién empieza y
 * el historial de salvas. El turno, el ganador, las vistas y las estadísticas se derivan del
 * historial, por lo que dos dispositivos con el mismo historial coinciden aunque cada uno
 * conozca solo su propia flota.
 *
 * - Un dispositivo: se conocen las dos flotas y cada jugada se hace con [fire].
 * - Dos dispositivos: cada dispositivo conoce solo su flota (la otra es null). El que dispara
 *   valida con [validateSalvo] y envía la [Salvo]; el que la recibe la resuelve sobre su flota
 *   con [resolve] y devuelve el [SalvoReport]; el que disparó lo aplica con [applyReport].
 *
 * Toda jugada inválida devuelve [EngineResult.Err] y deja el estado sin cambios.
 */
@Serializable
@ConsistentCopyVisibility
data class GameState internal constructor(
    val config: GameConfig,
    val fleetOne: Fleet?,
    val fleetTwo: Fleet?,
    val firstPlayer: Player,
    val history: List<SalvoReport>,
) {
    private val derived: Derived by lazy { replay() }

    fun fleet(player: Player): Fleet? = if (player == Player.ONE) fleetOne else fleetTwo

    /** Jugador que debe disparar, o null si la partida terminó. */
    val currentPlayer: Player? get() = derived.current
    val winner: Player? get() = derived.winner
    val isOver: Boolean get() = winner != null

    /** Tiros recibidos sobre el tablero de [player], en orden. */
    fun shotsReceived(player: Player): List<ShotRecord> = derived.received.getValue(player)

    /** Barcos de [player] ya hundidos, en el orden en que se hundieron. */
    fun sunkShips(player: Player): List<ShipPlacement> = derived.sunk.getValue(player)

    /** Celdas del tablero de [player] que barrió el sonar del rival, en orden. */
    fun scansReceived(player: Player): List<ScanRecord> = derived.scans.getValue(player)

    /** Tiros especiales que a [player] le quedan por usar en esta partida. */
    fun specialsLeft(player: Player): List<Special> =
        if (!config.specialShots) emptyList()
        else Special.entries - history.filter { it.shooter == player }.mapNotNull { it.special?.kind }.toSet()

    /** Celdas rivales sin disparar que alcanza [special] de [shooter], en el orden de [SpecialShot.cells]. */
    fun specialTargets(shooter: Player, special: SpecialShot): List<Coordinate> {
        val shot = shotsReceived(shooter.opponent).map { it.target }.toSet()
        return special.cells(config.boardSize).filter { it !in shot }
    }

    /**
     * Comprueba que [shooter] puede usar [special] ahora y devuelve su turno: la bomba con sus
     * celdas como tiros, el sonar sin tiros. No depende de cuántos tiros permite la salva.
     */
    fun validateSpecial(shooter: Player, special: SpecialShot): EngineResult<Salvo> {
        val current = currentPlayer ?: return EngineResult.Err(GameError.GameAlreadyOver)
        if (shooter != current) return EngineResult.Err(GameError.NotYourTurn(shooter, current))
        if (special.kind !in specialsLeft(shooter)) return EngineResult.Err(GameError.SpecialUnavailable(special.kind))
        if (!special.centre.isOn(config.boardSize)) return EngineResult.Err(GameError.ShotOutOfBounds(special.centre))
        val targets = specialTargets(shooter, special)
        if (targets.isEmpty()) return EngineResult.Err(GameError.SpecialWithoutTargets(special.centre))
        return EngineResult.Ok(Salvo(shooter, if (special.kind == Special.BOMB) targets else emptyList(), special))
    }

    /** Valida un turno normal o especial tal como llega, con las celdas que trae. */
    private fun validate(salvo: Salvo): EngineResult<Salvo> {
        val special = salvo.special ?: return validateSalvo(salvo.shooter, salvo.shots)
        return validateSpecial(salvo.shooter, special).flatMap { valid ->
            if (valid.shots == salvo.shots) EngineResult.Ok(valid)
            else EngineResult.Err(GameError.SpecialTargetsMismatch(valid.shots, salvo.shots))
        }
    }

    fun shipsAfloat(player: Player): Int = config.boardSize.fleet.size - sunkShips(player).size

    /**
     * Máximo de tiros del jugador de turno: 1 en reglas clásicas; con «salvas», uno por barco
     * propio a flote, limitado a las celdas rivales que quedan sin disparar. Puede disparar menos,
     * pero al menos 1; los que no usa se pierden. 0 si terminó.
     */
    val shotsAllowed: Int
        get() {
            val shooter = currentPlayer ?: return 0
            val wanted = if (config.salvo) shipsAfloat(shooter) else 1
            return minOf(wanted, config.boardSize.area - shotsReceived(shooter.opponent).size)
        }

    /** Comprueba que [shooter] puede disparar [shots] ahora, sin cambiar el estado. */
    fun validateSalvo(shooter: Player, shots: List<Coordinate>): EngineResult<Salvo> {
        val current = currentPlayer ?: return EngineResult.Err(GameError.GameAlreadyOver)
        if (shooter != current) return EngineResult.Err(GameError.NotYourTurn(shooter, current))
        shots.firstOrNull { !it.isOn(config.boardSize) }?.let { return EngineResult.Err(GameError.ShotOutOfBounds(it)) }
        val seen = mutableSetOf<Coordinate>()
        shots.firstOrNull { !seen.add(it) }?.let { return EngineResult.Err(GameError.RepeatedShotInSalvo(it)) }
        val shot = shotsReceived(shooter.opponent).map { it.target }.toSet()
        shots.firstOrNull { it in shot }?.let { return EngineResult.Err(GameError.CellAlreadyShot(it)) }
        if (shots.size !in 1..shotsAllowed) return EngineResult.Err(GameError.WrongShotCount(shotsAllowed, shots.size))
        return EngineResult.Ok(Salvo(shooter, shots))
    }

    /** Dispara una salva y la resuelve sobre la flota rival, que este dispositivo debe conocer. */
    fun fire(shooter: Player, shots: List<Coordinate>): EngineResult<Move> = resolve(Salvo(shooter, shots))

    /** Dispara un solo tiro (reglas sin salvas). */
    fun fire(shooter: Player, shot: Coordinate): EngineResult<Move> = fire(shooter, listOf(shot))

    /** Usa un tiro especial y lo resuelve sobre la flota rival, que este dispositivo debe conocer. */
    fun fire(shooter: Player, special: SpecialShot): EngineResult<Move> =
        validateSpecial(shooter, special).flatMap { resolve(it) }

    /**
     * Valida [salvo] y calcula sus resultados sobre la flota del defensor. En el modo dos
     * dispositivos lo llama el dispositivo que recibe los tiros, sobre su propia flota.
     */
    fun resolve(salvo: Salvo): EngineResult<Move> = validate(salvo).flatMap { valid ->
        val defender = valid.shooter.opponent
        val fleet = fleet(defender) ?: return EngineResult.Err(GameError.FleetUnknown(defender))
        val hits = shotsReceived(defender).filter { it.isHit }.map { it.target }.toMutableSet()
        val records = valid.shots.map { target ->
            val ship = fleet.shipAt(target)
            val result = when {
                ship == null -> ShotResult.Miss
                else -> {
                    hits += target
                    if (ship.cells.all { it in hits }) ShotResult.Sunk(ship) else ShotResult.Hit
                }
            }
            ShotRecord(target, result)
        }
        val scan = valid.special?.takeIf { it.kind == Special.SONAR }?.let { sonar ->
            specialTargets(valid.shooter, sonar).map { ScanRecord(it, fleet.shipAt(it) != null) }
        }.orEmpty()
        val report = SalvoReport(valid.shooter, records, valid.special, scan)
        EngineResult.Ok(Move(copy(history = history + report), report))
    }

    /**
     * Aplica los resultados que calculó el otro dispositivo para una salva propia. Rechaza
     * reportes que no corresponden a una salva válida ahora o que son incoherentes.
     */
    fun applyReport(report: SalvoReport): EngineResult<GameState> =
        validate(report.salvo).flatMap { salvo ->
            val defender = salvo.shooter.opponent
            if (fleet(defender) != null) {
                return@flatMap resolve(salvo).flatMap { move ->
                    if (move.report == report) EngineResult.Ok(move.state)
                    else EngineResult.Err(GameError.InvalidReport("los resultados no coinciden con la flota"))
                }
            }
            val scanned = salvo.special?.takeIf { it.kind == Special.SONAR }?.let { specialTargets(salvo.shooter, it) }.orEmpty()
            if (report.scan.map { it.target } != scanned) {
                return@flatMap EngineResult.Err(GameError.InvalidReport("el sonar no barrió las celdas que le corresponden"))
            }
            val hits = shotsReceived(defender).filter { it.isHit }.map { it.target }.toMutableSet()
            val sunkTypes = sunkShips(defender).map { it.type }.toMutableSet()
            val sunkCells = sunkShips(defender).flatMap { it.cells }.toMutableSet()
            for (record in report.shots) {
                val result = record.result
                if (result == ShotResult.Miss) continue
                hits += record.target
                if (result !is ShotResult.Sunk) continue
                val ship = result.ship
                val cells = ship.cells
                val problem = when {
                    ship.type !in config.boardSize.fleet -> "el ${ship.type} no es de esta flota"
                    !sunkTypes.add(ship.type) -> "el ${ship.type} ya estaba hundido"
                    cells.any { !it.isOn(config.boardSize) } -> "el ${ship.type} se sale del tablero"
                    record.target !in cells -> "el tiro en ${record.target} no toca al ${ship.type}"
                    !cells.all { it in hits } -> "el ${ship.type} tiene celdas sin impacto"
                    cells.any { it in sunkCells } -> "el ${ship.type} se superpone con un barco hundido"
                    else -> null
                }
                if (problem != null) return@flatMap EngineResult.Err(GameError.InvalidReport(problem))
                sunkCells += cells
            }
            EngineResult.Ok(copy(history = history + report))
        }

    /** Tablero propio de [player]: su flota y los tiros recibidos. Requiere conocer su flota. */
    fun ownBoard(player: Player): EngineResult<BoardView> {
        val fleet = fleet(player) ?: return EngineResult.Err(GameError.FleetUnknown(player))
        return EngineResult.Ok(BoardView.build(config.boardSize, fleet.ships, shotsReceived(player), sunkShips(player)))
    }

    /**
     * Lo que [viewer] descubrió del tablero rival: agua, impactos, barcos hundidos y lo que barrió
     * su sonar. Se arma solo con los resultados de los tiros, nunca con la flota rival.
     */
    fun targetBoard(viewer: Player): BoardView = BoardView.build(
        config.boardSize, emptyList(), shotsReceived(viewer.opponent), sunkShips(viewer.opponent), scansReceived(viewer.opponent),
    )

    fun stats(): GameStats {
        val turns = mutableMapOf(Player.ONE to 0, Player.TWO to 0)
        history.forEachIndexed { i, report ->
            if (i == 0 || history[i - 1].shooter != report.shooter) turns[report.shooter] = turns.getValue(report.shooter) + 1
        }
        val players = Player.entries.associateWith { p ->
            val mine = history.filter { it.shooter == p }
            PlayerStats(shots = mine.sumOf { it.shots.size }, hits = mine.sumOf { it.hits }, turns = turns.getValue(p))
        }
        return GameStats(winner, turns.values.sum(), players)
    }

    private class Derived(
        val current: Player?,
        val winner: Player?,
        val received: Map<Player, List<ShotRecord>>,
        val sunk: Map<Player, List<ShipPlacement>>,
        val scans: Map<Player, List<ScanRecord>>,
    )

    private fun replay(): Derived {
        val received = Player.entries.associateWith { mutableListOf<ShotRecord>() }
        val sunk = Player.entries.associateWith { mutableListOf<ShipPlacement>() }
        val scans = Player.entries.associateWith { mutableListOf<ScanRecord>() }
        var current: Player? = firstPlayer
        var winner: Player? = null
        for (report in history) {
            val defender = report.shooter.opponent
            received.getValue(defender) += report.shots
            scans.getValue(defender) += report.scan
            sunk.getValue(defender) += report.sunk
            if (sunk.getValue(defender).size == config.boardSize.fleet.size) {
                winner = report.shooter
                current = null
                break
            }
            current = if (config.repeatTurnOnHit && report.hits > 0) report.shooter else defender
        }
        return Derived(current, winner, received, sunk, scans)
    }

    companion object {
        /**
         * Empieza una partida. En un dispositivo se pasan las dos flotas; en dos dispositivos, solo la
         * propia y null para la rival. Cada flota conocida se valida contra [config].
         */
        fun start(
            config: GameConfig,
            fleetOne: Fleet?,
            fleetTwo: Fleet?,
            firstPlayer: Player = Player.ONE,
        ): EngineResult<GameState> {
            if (fleetOne == null && fleetTwo == null) return EngineResult.Err(GameError.NoFleetKnown)
            for (fleet in listOfNotNull(fleetOne, fleetTwo)) {
                Fleet.validate(config, fleet.ships).errorOrNull()?.let { return EngineResult.Err(it) }
            }
            return EngineResult.Ok(GameState(config, fleetOne, fleetTwo, firstPlayer, emptyList()))
        }

        /** Revalida un estado deserializado repitiendo su historial jugada por jugada. */
        internal fun restore(decoded: GameState): EngineResult<GameState> =
            decoded.history.fold(start(decoded.config, decoded.fleetOne, decoded.fleetTwo, decoded.firstPlayer)) { acc, report ->
                acc.flatMap { it.applyReport(report) }
            }
    }
}
