# Set up your own games

The mod contains no games, no emulator cores and no BIOS files. To use your own ROMs, follow these three steps. Only use
games you are allowed to, for example copies of your own cartridges.

The block canvas needs the same as the Game Boy. PC, rifts and world chest work without any of this.

## 1. Find the folder

Everything goes into the folder `crtconsole` in your Minecraft game folder. Create it if it does not exist.

| How you start Minecraft | Folder |
|---|---|
| Launcher, Windows | `%APPDATA%\.minecraft\crtconsole` |
| Launcher, macOS | `~/Library/Application Support/minecraft/crtconsole` |
| Launcher, Linux | `~/.minecraft/crtconsole` |
| From the source (`./gradlew runClient`) | `run/crtconsole` in the project folder |

If your launcher profile uses a different game folder, that one counts.

## 2. Put your games in

Each console has its own folder in `crtconsole/roms`:

```
crtconsole/
├── roms/
│   ├── snes/      Super Nintendo          .sfc .smc .swc .fig   (also .zip .7z)
│   ├── nes/       NES                     .nes .unf .unif       (also .zip .7z)
│   ├── gb/        Game Boy and Color      .gb .gbc              (also .zip .7z)
│   ├── gba/       Game Boy Advance        .gba                  (also .zip .7z)
│   ├── n64/       Nintendo 64             .n64 .z64 .v64        (also .zip .7z)
│   ├── nds/       Nintendo DS             .nds                  (unpacked)
│   ├── megacd/    Sega Mega-CD            .cue with all its track files, or .chd
│   └── a7800/     Atari 7800              .a78                  (also .zip .7z)
├── cores/         the emulator cores, see step 3
└── system/        BIOS files, only for the Mega-CD
```

- Subfolders are fine, and so are symbolic links to a collection you already have.
- The mod creates a console's folder itself the first time you click on its television.
- New games show up the next time you click on the television. No restart needed.

## 3. Download the emulator cores

Each console needs a core from the [libretro buildbot](https://buildbot.libretro.com/nightly/). You only need those for
your consoles.

| System | Download folder | Ending |
|---|---|---|
| Windows | [windows/x86_64/latest](https://buildbot.libretro.com/nightly/windows/x86_64/latest/) | `.dll` |
| macOS, Apple silicon | [apple/osx/arm64/latest](https://buildbot.libretro.com/nightly/apple/osx/arm64/latest/) | `.dylib` |
| macOS, Intel | [apple/osx/x86_64/latest](https://buildbot.libretro.com/nightly/apple/osx/x86_64/latest/) | `.dylib` |
| Linux | [linux/x86_64/latest](https://buildbot.libretro.com/nightly/linux/x86_64/latest/) | `.so` |

| Console | File |
|---|---|
| Super Nintendo | `snes9x_libretro` |
| NES | `fceumm_libretro` |
| Game Boy, block canvas | `gambatte_libretro` |
| Game Boy Advance | `mgba_libretro` |
| Nintendo 64 | `mupen64plus_next_libretro` |
| Nintendo DS | `desmume_libretro` |
| Mega-CD | `genesis_plus_gx_libretro` |
| Atari 7800 | `prosystem_libretro` |

Unpack the zip file and put the file inside it into `crtconsole/cores` without renaming it, for example
`crtconsole/cores/snes9x_libretro.dll`. The cores have licenses of their own; some, such as snes9x, do not allow
commercial use.

**macOS** blocks cores that were downloaded with a browser. Unblock them in the Terminal:

```sh
xattr -d com.apple.quarantine ~/Library/"Application Support"/minecraft/crtconsole/cores/*.dylib
```

**Mega-CD:** the BIOS files `bios_CD_E.bin` (Europe), `bios_CD_U.bin` (USA) and `bios_CD_J.bin` (Japan) go into
`crtconsole/system`. You need the one for the region of your games.

## Play

Put down the television of your console, right-click it, type part of the name and press Enter. The keys are shown at the
start and listed in the [README](README.md#controls).

Your saves are in `crtconsole/saves`. Keep a copy of that folder when you move to another computer.

## If something does not work

| Message or problem | Solution |
|---|---|
| "No … games yet" | The games are in the wrong folder. The message names the right one. |
| "The … core is missing" | The core is not in `cores` or has another name. The message names the expected one. |
| "Could not load libretro core" | The core does not fit your system, or macOS blocks it (see above). |
| "contains no … game" | No file in the archive has a matching ending. |
| "does not accept" | The core does not know this game, or the file is damaged. |

So far the mod is tested only on a Mac with Apple silicon.
