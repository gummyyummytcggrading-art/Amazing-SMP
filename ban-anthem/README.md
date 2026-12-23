# LifeSMP Ban Anthem (Minecraft Java 26.3 / Fabric)

This project builds the server-side Fabric mod for LifeSMP.

## Commands

- `/bananthem <player>` — play the anthem to one online player and repeat it.
- `/bananthem stop <player>` — stop the anthem for that player.
- `/bananthem stopall` — stop all active anthem loops.

All commands require permission level 2 (operator).

## Important audio-pack step

The mod registers the sound ID `lifesmp_ban_anthem:ban_anthem`. The matching OGG audio must be supplied as a server resource pack at:

`assets/lifesmp_ban_anthem/sounds/ban_anthem.ogg`

and the pack must contain `assets/lifesmp_ban_anthem/sounds.json`. The server resource pack must be configured and required separately. The MP3 itself is not installed in the server `mods` folder.

## Build

GitHub Actions builds the JAR with Java 25, Gradle 9.6.0, Fabric Loom 1.17.21 and Fabric API 0.165.0+26.3. Open the Actions tab and download the `lifesmp-ban-anthem` artifact after a successful run.

This is a source project; do not install a JAR until the build succeeds and the matching audio resource pack is added.
