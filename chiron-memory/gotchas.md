# gotcha

A non-obvious pitfall or trap, learned the hard way.

## FLAG_SECURE blanks screenshots on API < 33

What: During a local match the app hides its Recents snapshot. API 33+ uses setRecentsScreenshotEnabled(false); older APIs fall back to FLAG_SECURE, and there `adb screencap` returns an empty file · Why: FLAG_SECURE blocks every capture, not only the Recents thumbnail. The project's emulators run API 26 · Where: app/src/main/java/com/battleship/ui/game/LocalGame.kt (HideFromRecents) · Learned: on an emulator, `adb emu screenrecord screenshot <dir>` captures from the host and is not blanked (verified 2026-11-27 on API 26 during a local match; the file is named by the second, so use a new dir per frame). Otherwise disable HideFromRecents in a throwaway copy, never in the repo
## Nearby endpoint IDs change on every reconnection

What: Nearby Connections assigns a new endpointId each time two phones connect, so a dropped game is re-identified by a session token carried in the endpoint info ("token|name"), and only the guest re-initiates (host re-advertises, guest rediscovers and requests) · Why: matching by endpointId never finds the old rival after a drop, and both sides requesting at once makes the connections collide · Where: app/src/main/java/com/battleship/nearby/NearbySession.kt (onLinkDown, onFound, onInitiated), Transport.kt (EndpointInfo) · Learned: identify peers by an app-level token, never by transport-assigned IDs
## Naval shot effects are measured in cells of the 3×3 area and must end before the game-over jump

What: `ShotEffect` receives the 3×3-cell area centred on the impact (`shotEffectArea`). Naval takes one cell as `u = size.minDimension / 3`, keeps every reach under `REACH = 1.42` cells and clips to the area (`TimedEffect(clip = true)`); the 52 dp minimum radius only applies to the whole-board victory/defeat effects. The sunk effect lasts `SUNK_MS = 1800` · Why: an effect sized in dp or from the overlay spills out of its area and a contiguous salvo merges into a blur; and the game shows the effect 280 ms after the shot (`RESULT_DELAY_MS`) and jumps to the end of the match at 2200 ms (`FINISH_DELAY_MS`), so a winning sunk longer than ~1900 ms is cut · Where: app/src/main/java/com/battleship/theme/naval/NavalEffects.kt (`REACH`, `SUNK_MS`, `drawNavalShotFrame`); ui/game/BattleScreen.kt, LocalGame.kt, NearbyGame.kt for the delays · Learned: keep the core (fireball ≤ ~.5 cell, flash ≤ .8 cell) inside its own cell so three contiguous shots stay readable; if those delays change, re-check `SUNK_MS`
