package com.battleship.online

import kotlin.random.Random

/**
 * Código de sala: 6 letras mayúsculas, fácil de dictar. Sin dígitos y sin las letras que se
 * confunden al leer o dictar (I con 1 y L, O con 0). Quedan 23 letras: 23⁶ ≈ 148 millones de
 * códigos. La unicidad entre salas activas la garantiza el servidor (database.rules.json).
 */
object RoomCode {
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ"
    const val LENGTH = 6

    fun random(random: Random = Random.Default): String =
        (1..LENGTH).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    /**
     * Lo que escribió la persona, en mayúsculas y sin espacios ni guiones; null si no puede ser
     * un código (largo distinto o con letras que nunca se usan).
     */
    fun normalize(input: String): String? {
        val code = input.filterNot { it.isWhitespace() || it == '-' }.uppercase()
        return code.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }
}
