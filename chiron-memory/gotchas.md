# gotcha

A non-obvious pitfall or trap, learned the hard way.

## FLAG_SECURE blanks screenshots on API < 33

What: During a local match the app hides its Recents snapshot. API 33+ uses setRecentsScreenshotEnabled(false); older APIs fall back to FLAG_SECURE, and there `adb screencap` returns an empty file · Why: FLAG_SECURE blocks every capture, not only the Recents thumbnail. The project's emulators run API 26 · Where: app/src/main/java/com/battleship/ui/game/LocalGame.kt (HideFromRecents) · Learned: for visual checks on old-API emulators, disable HideFromRecents in a throwaway copy, never in the repo
