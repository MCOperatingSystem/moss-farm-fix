# Moss Farm Fix

A Fabric mod that keeps moss farms from breaking on laggy servers. Only the server needs it; players join with a normal game. It also works in singleplayer.

Minecraft 1.21.11 to 26.4. No other mods needed, nothing to set up.

## What it fixes

The stone in a moss farm comes from lava flowing down into water. When the farm moves the stone away, water should flow back into the gap before the lava does. Sometimes the lava already had its flow check waiting from before, so it goes first, touches the water and leaves cobblestone, which moss can't grow on. The same happens when the water's chunk is loaded but isn't running yet.

With the mod, lava that is about to flow down first looks for water that can reach that gap and still has a flow check to do. If there is some, the lava waits its normal delay (1.5 seconds) and looks again. It stops waiting after 5 seconds, unless the water's chunk is paused. All other lava behaves as in vanilla, cobblestone generators included.

It doesn't remove cobblestone that is already in a farm: replace that with stone once.

## Building

`./gradlew build` builds one jar per Minecraft version into `versions/*/build/libs/` (needs Java 25). Versions are set up in `stonecutter.properties.toml`. Every merge to `main` publishes a release with all jars and `builds.json` for the MC OS launcher.

`python3 scripts/test_server.py MINECRAFT PORT [MOD_JAR]` runs stone generators on a real server in `run/`, with or without the mod, and prints what they made.
