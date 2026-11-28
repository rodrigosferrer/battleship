# decision

A choice made and the reasoning behind it — the path taken over the alternatives.

## Game state is derived from salvo history, never from the rival fleet

What: `GameState` persists only config, the fleets this device knows (rival is null in two-phone mode), first player and the list of `SalvoReport`s; turn, winner, ships afloat, salvo size, rival view and stats are all replayed from that history. Two-phone flow is `validateSalvo` on the shooter → `resolve` on the defender's own fleet → `applyReport` on the shooter. · Why: both devices must apply identical rules while each knows only its own fleet, and a saved game must restore exactly; anything computed from the rival fleet would diverge between devices or leak hidden ships. · Where: engine/src/main/kotlin/com/battleship/engine/GameState.kt · Learned: rules that both peers must agree on can only depend on data both peers have (shot results), so `Hit` carries no ship identity and only `Sunk` reveals the full placement.
## Local match viewer is explicit and persisted

What: In the one-phone mode the player whose boards are shown (`viewer`) is stored in the match and only changes when the handoff curtain is lifted; it is never derived from `currentPlayer`. Restores always come back with the curtain up for the player on turn · Why: after a miss `currentPlayer` flips immediately, so deriving the view from it would show the next player's fleet to the one still holding the phone. A system kill or a return from background must not expose any board either · Where: app/src/main/java/com/battleship/game/LocalMatch.kt, ui/game/LocalGame.kt · Learned: on shared-device games, "who is looking" is separate state from "whose turn it is"
