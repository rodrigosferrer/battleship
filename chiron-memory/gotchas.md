# gotcha

A non-obvious pitfall or trap, learned the hard way.

## FLAG_SECURE blanks screenshots on API < 33

What: During a local match the app hides its Recents snapshot. API 33+ uses setRecentsScreenshotEnabled(false); older APIs fall back to FLAG_SECURE, and there `adb screencap` returns an empty file · Why: FLAG_SECURE blocks every capture, not only the Recents thumbnail. The project's emulators run API 26 · Where: app/src/main/java/com/battleship/ui/game/LocalGame.kt (HideFromRecents) · Learned: for visual checks on old-API emulators, disable HideFromRecents in a throwaway copy, never in the repo
## Nearby endpoint IDs change on every reconnection

What: Nearby Connections assigns a new endpointId each time two phones connect, so a dropped game is re-identified by a session token carried in the endpoint info ("token|name"), and only the guest re-initiates (host re-advertises, guest rediscovers and requests) · Why: matching by endpointId never finds the old rival after a drop, and both sides requesting at once makes the connections collide · Where: app/src/main/java/com/battleship/nearby/NearbySession.kt (onLinkDown, onFound, onInitiated), Transport.kt (EndpointInfo) · Learned: identify peers by an app-level token, never by transport-assigned IDs
## Auto-advance delays must outlast the longest shot effect

What: After a report, BattleScreen waits RESULT_DELAY_MS (280 ms) before starting the shot effects, and LocalGame/NearbyGame advance on their own (HANDOFF_DELAY_MS, FINISH_DELAY_MS) on a wall-clock timer that knows nothing about the effects. Those delays must be ≥ 280 ms + the longest ShotEffect of any theme (Naval SUNK_MS = 2000 ms) · Why: a shorter delay swaps the screen mid-effect and cuts the last shot's animation; at 2200 ms the Naval sinking was cut · Where: app/src/main/java/com/battleship/ui/game/LocalGame.kt, ui/nearby/NearbyGame.kt, theme/naval/NavalEffects.kt · Learned: when lengthening a theme effect, re-check these delays; slowing animations with `settings put global animator_duration_scale` makes effects outlast the timers, so an early auto-advance under that setting is a test artifact
