# convention

A rule the codebase follows — naming, patterns, and where things live.

## Per-theme resources live inside the theme package

What: Each theme keeps its Android resources in `app/src/main/java/com/battleship/theme/<id>/res/` (already listed in `res.srcDirs`), named with the `<id>_` prefix (e.g. `naval_fx_hit.wav`, `naval_barlow_regular.ttf`); docs, licenses, tools and captures sit next to the Kotlin files and are not packaged into the APK · Why: a theme's diff stays confined to its own package and prefix, and non-res files under `src/main/java` are never copied into the APK (verified with `unzip -l`) · Where: app/build.gradle.kts (res.srcDirs), app/src/main/java/com/battleship/theme/naval/ · Learned: third-party font notices must travel inside the APK some other way — OFL fonts carry their copyright and license in the TTF name table (IDs 0, 13, 14)
