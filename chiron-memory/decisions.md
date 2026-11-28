# decision

A choice made and the reasoning behind it — the path taken over the alternatives.

## Game state is derived from salvo history, never from the rival fleet

What: `GameState` persists only config, the fleets this device knows (rival is null in two-phone mode), first player and the list of `SalvoReport`s; turn, winner, ships afloat, salvo size, rival view and stats are all replayed from that history. Two-phone flow is `validateSalvo` on the shooter → `resolve` on the defender's own fleet → `applyReport` on the shooter. · Why: both devices must apply identical rules while each knows only its own fleet, and a saved game must restore exactly; anything computed from the rival fleet would diverge between devices or leak hidden ships. · Where: engine/src/main/kotlin/com/battleship/engine/GameState.kt · Learned: rules that both peers must agree on can only depend on data both peers have (shot results), so `Hit` carries no ship identity and only `Sunk` reveals the full placement.
