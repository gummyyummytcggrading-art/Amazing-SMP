# LifeSMP Special Mannequins

Server-side Fabric mod for Minecraft 26.3.

## Operator setup

1. Run `/lsm mannequin summon` to spawn a special mannequin.
2. Hold a command block and right-click the mannequin.
3. Run `/lsm mannequin set <command>`, for example:
   `/lsm mannequin set spawn`
4. Players left-click the mannequin to run the saved command as themselves.

Use `/lsm mannequin clear` to remove its assigned command.

Only server operators can summon or configure special mannequins. Commands are executed using the clicking player's command source and permissions; the mod does not grant operator privileges.

Install the built JAR in the server's `mods` folder. Players do not need the mod installed.
