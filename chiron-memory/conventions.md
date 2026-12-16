# convention

A rule the codebase follows — naming, patterns, and where things live.

## Theme resources are shared and carry the theme prefix

What: Every theme's fonts and sounds live in `ui/src/commonMain/composeResources/font/` and `files/`, named with the `<id>_` prefix (e.g. `naval_fx_hit.wav`, `naval_barlow_regular.ttf`); docs, licenses, tools and captures sit next to the theme's Kotlin files and are not packaged into the APK or the web app · Why: Compose resources have one folder per module, so only the prefix keeps the themes apart · Where: ui/src/commonMain/composeResources/, ui/src/commonMain/kotlin/com/battleship/theme/naval/ · Learned: third-party font notices must travel inside the app some other way — OFL fonts carry their copyright and license in the TTF name table (IDs 0, 13, 14)
## Theme effects are captured frame by frame from a debug-only harness

What: To capture a theme's effects frame by frame, launch `MinimalCaptureActivity` (debug build only) with intent extras: `scene` (frames|board|fleet|placement|battle), `outcome`, `t` (0..1), `cell` (dp) and `gray`. It draws each effect frozen at time t from pure `DrawScope.drawX(t)` functions; the composable effect only wraps them in its Timeline · Why: an `adb screencap` of a running animation lands on a random frame, so captures can't be repeated or compared · Where: app/src/debug/java/com/battleship/theme/minimal/capture/ (CaptureHooks, MinimalCaptureActivity), ui/src/commonMain/kotlin/com/battleship/theme/minimal/MinimalEffects.kt · Learned: write each effect as `draw(t)` plus a thin animated wrapper. For "before" captures, build the harness in a throwaway worktree with the old draw functions swapped into CaptureHooks
