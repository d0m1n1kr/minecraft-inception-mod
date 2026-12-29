# Install the mod

You need Minecraft Java Edition **26.4.1** and the normal Minecraft launcher. It takes about five minutes.

## 1. Install Fabric

1. Download the installer from [fabricmc.net](https://fabricmc.net/use/installer/) and open it.
2. Choose Minecraft version **26.4.1**, leave the rest as it is and click **Install**.

The launcher now has a profile called `fabric-loader-26.4.1`.

## 2. Download two files

- **The mod:** `crtconsole-….jar` from the [releases page](https://github.com/d0m1n1kr/minecraft-inception-mod/releases), under "Assets"
- **Fabric API** for 26.4.1 from [Modrinth](https://modrinth.com/mod/fabric-api/versions?g=26.4.1)

Do not unpack the files.

## 3. Put both into the mods folder

| System | Folder |
|---|---|
| Windows | `%APPDATA%\.minecraft\mods` |
| macOS | `~/Library/Application Support/minecraft/mods` |
| Linux | `~/.minecraft/mods` |

Create the folder `mods` if it does not exist. On Windows, paste the path into the address bar of the Explorer. On macOS,
choose **Go → Go to Folder…** in the Finder and paste it there.

## 4. Play

Choose the Fabric profile in the launcher and start the game. In a creative world, open the inventory, turn to the second
page with the arrows at the top right, and choose "Game Consoles".

**Back up worlds you care about first.** This is an early version.

The PC, the rifts and the world chest work right away. For the televisions and the block canvas, go on with
[Set up your own games](ROMS.md).

## Update or remove

To update, replace the old `crtconsole-….jar` in the `mods` folder with the new one. To remove the mod, delete it there.
Its blocks and items then disappear from your worlds. Your games and saves stay in the folder `crtconsole` next to `mods`.

## If something does not work

| Problem | Solution |
|---|---|
| The page "Game Consoles" is missing | You started the normal profile. Choose the Fabric one. |
| Fabric reports a missing or wrong mod at the start | Fabric API is missing in `mods`, or it is for another Minecraft version. |
| The PC does not start | The reason is in `crtconsole/pc/output.log`. |

If that does not help, open an [issue](https://github.com/d0m1n1kr/minecraft-inception-mod/issues). Say which system you
use, and add `logs/latest.log` from your game folder.
