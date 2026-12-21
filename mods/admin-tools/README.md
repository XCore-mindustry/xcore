# AdminTools

Client tools for XCore moderators on Mindustry v160. Install `AdminTools.jar` on Desktop or Android through **Mods → Import Mod**, then restart the game. When updating an older version, replace the existing mod. The mod ID remains `admintools-mod`.

- **Ctrl+H** opens tile history. Tap a tile to inspect changes on a server running TileLogger.
- **Ctrl+P** opens the server portal.
- **Ctrl+R** opens targeted rollback for administrators on a server running TileLogger.
- The dock also provides sign-in and camera controls on supported devices. The player list opens the ban form on an XCore server. The server checks permissions.

## Development

Run from the repository root with JDK 25. The mod and its bundled libraries target Java 17.
The root build runs JVM checks. For the Android build, set `ANDROID_HOME` to an SDK with a recent platform installed. The separate release task builds and verifies both the application and the Java library backports for Android API 21.

```sh
./gradlew :mods:admin-tools:check
./gradlew :mods:admin-tools:runMindustryDesktop -Pdev=true
./gradlew :mods:admin-tools:runMindustryDesktop -Pscreen=history -Pmobile=portrait -Pscreenshot=/tmp/history.png
./gradlew :mods:admin-tools:releaseJar -Prelease
```

The development harness supports F8 and the scenes `history`, `portal`, `all`, `ban`, `auth`, `freecam`, `dock_collapsed`, `dock_expanded` and `saved`, which shows the windows as the previous run left them. Use `-Pmobile=landscape` or `-Pwidth=1400 -Pheight=860` to check another size. Use only test data for captures.

Distribute only `mods/admin-tools/build/libs/AdminTools.jar`. Release tags use `admin-tools/vX.Y.Z` and must match the version in [mod.json](mod.json). The release excludes developer tools.

[Design, migration and verification](../../docs/admin-tools/README.md) · [Original repository](https://github.com/XCore-mindustry/AdminTools)
