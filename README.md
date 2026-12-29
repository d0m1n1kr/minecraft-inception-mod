# CRT Console

A Fabric mod for Minecraft 26.4.1. Old televisions play real console games, and the PC on your desk runs a second
Minecraft that you can walk into.

**[Project page with pictures](https://d0m1n1kr.github.io/minecraft-inception-mod/)** ·
**[Install](INSTALL.md)** · **[Set up your own games](ROMS.md)**

![A Game Boy picture built from blocks in the Minecraft sky](docs/images/canvas.jpg)

- **Televisions** for eight consoles. Emulation is done by libretro cores; the picture is on the television in the
  world, and the sound comes from the block.
- **Block canvas:** Game Boy games as a wall of 160 × 144 blocks in the sky.
- **PC:** runs a second, real Minecraft.
- **Rifts:** walk from one Minecraft into the other, with everything you carry.
- **World chest:** the same contents in every world.

**Games, emulator cores and BIOS files are not included.**

This is an early version, so far tested only on a Mac with Apple silicon.

## Getting started

1. [Install the mod](INSTALL.md) from the [releases page](https://github.com/d0m1n1kr/minecraft-inception-mod/releases).
2. For the televisions and the canvas, [set up your own games](ROMS.md). PC, rifts and world chest work right away.

All blocks are in the creative inventory on the page "Game Consoles".

### Recipes

| Item | Recipe |
|---|---|
| Television, canvas, PC | top row: three iron ingots; middle row: glass pane, *ingredient*, iron ingot; bottom row: three planks |
| World chest | chest in the middle, ender pearls on the four sides, obsidian in the corners |
| Rift shard | ender pearl, amethyst shard and redstone, in any arrangement |

The *ingredient* is redstone for the Super Nintendo, red dye for the NES, lime dye for the Game Boy, purple dye for the
Game Boy Advance, a gold ingot for the Nintendo 64, quartz for the Nintendo DS, the music disc "13" for the Mega-CD,
orange dye for the Atari 7800, light gray concrete for the canvas and a crafting table for the PC.

## Televisions

![Televisions with different consoles](docs/images/televisions.jpg)

![Starting a game on a television](docs/images/console.gif)

Right-click a television, type part of a game's name and press Enter. The console stays on when you put the controller
down. It pauses when you are more than 32 blocks away and goes off when its block is broken.

| Console | Folder | Core | Game files |
|---|---|---|---|
| Super Nintendo | `snes` | `snes9x` | `.sfc` `.smc` `.swc` `.fig`, also in zip/7z |
| NES | `nes` | `fceumm` | `.nes` `.unf` `.unif`, also in zip/7z |
| Game Boy and Game Boy Color | `gb` | `gambatte` | `.gb` `.gbc`, also in zip/7z |
| Game Boy Advance | `gba` | `mgba` | `.gba`, also in zip/7z |
| Nintendo 64 | `n64` | `mupen64plus_next` | `.n64` `.z64` `.v64`, also in zip/7z |
| Nintendo DS | `nds` | `desmume` | `.nds` |
| Sega Mega-CD | `megacd` | `genesis_plus_gx` | `.cue` with its track files, `.chd`; also Mega Drive cartridges `.md` `.gen` `.smd` |
| Atari 7800 | `a7800` | `prosystem` | `.a78`, also in zip/7z |

If an archive holds several versions of a game, the best one is used: first one marked as verified (`[!]`), else one
without remarks.

### Controls

Keys go by their position on the keyboard, not by the letter printed on them. I J K L lie like the four buttons on the
right of a gamepad. The game shows which button is which when it starts.

| Key | Function |
|---|---|
| Arrow keys or WASD | control pad |
| I, J, K, L | the four buttons (SNES: X, Y, B, A) |
| Q, E (also U, O) | shoulder buttons L, R |
| Enter, Right Shift | Start, Select |
| Tab | large picture on/off |
| F5, F8 | save, load state |
| F9, F10 | reset, power off |
| Esc | put the controller down; the console keeps running |

- **Nintendo 64:** WASD is the analog stick, the arrow keys are the C buttons, T F G H the control pad, K is A, J is B,
  Space is Z.
- **Nintendo DS:** the mouse is the pen on the lower screen, in the large picture.

## Block canvas

The "Block Canvas (Game Boy)" shows its picture as a wall of blocks, one for each pixel. The lightest shade stays
empty, so the sky is the background. Game Boy Color games are reduced to four shades by brightness.

- The wall floats 112 blocks behind the block, starting 8 blocks above it. Your view turns to it when the game starts.
- Set your render distance to at least 10 chunks. The wall replaces only air, so hills in the way hide part of it.
- The blocks exist only on your client. They are never saved, have no collision and vanish when you switch it off.
- After Esc, click anywhere on the picture to get back into the game.

## PC

![Starting Minecraft on the PC](docs/images/pc.gif)

Right-click the PC to start it. Keyboard and mouse then go to the second Minecraft.

| Key | Function |
|---|---|
| F10 | switch between the monitor in the world and the full window |
| F12 | get up; the game on the PC pauses |
| Shift+F10, Shift+F12 | the same for a PC inside the PC |

- The second Minecraft is a process of its own without a window (800 × 600, 30 frames per second, up to 2 GB of Java
  memory). It keeps its worlds and settings in `crtconsole/pc/`.
- A PC inside the PC works too, up to two levels deep.
- Only the game you are in runs. The others stand still, but still take about 1.5 GB of memory each.
- Its sound comes from the block and fades out over 16 blocks.
- If you close a world while the PC is on, it starts again with the same world the next time, and takes you back in if
  you were in there.
- If it does not start, the reason is in `crtconsole/pc/output.log`.
- It is tested only on macOS so far. On Windows it is started in a different way, which is not tested there yet.

## Rifts

![Through a purple rift into the other game, and back through a golden one](docs/images/rift.gif)

A rift connects a Minecraft with the one on its PC. Step in and you come out at the same coordinates of the other game,
with everything you carry. **Purple** rifts lead in, to the game on the PC. **Golden** ones lead out.

- Both games need an open singleplayer world. Otherwise the rift leads nowhere.
- A lasting rift opens beside the PC. Others are rare: one opens by chance near you every 45 minutes on
  average and closes after three minutes.
- A **rift shard** opens a rift for three minutes where you use it: inward, or outward if you sneak.
- Going in, you borrow the figure of the inner game. Its own things are put aside, and it gets them and its old place
  back when you leave.
- You can also sit at the PC and walk the inner figure out. You are then back in your own body, which keeps its things
  and gets those the figure carried.
- "Save and Quit to Title" over there ends the whole game. When you open your world again, you go on over there.
- Health, hunger and experience do not travel, and the game mode is that of the other world.
- If you die over there, you wake up at home where you entered the rift. Your things stay where you died.
- Room is made at the other end if necessary, and lava is walled off with obsidian. Chests and bedrock are left alone.

## World chest

![Things go into the chest in one game and come out in the other](docs/images/chest.gif)

All world chests have the same contents: in every world of this game folder and in the Minecraft on the PC. The contents
are in `crtconsole/world_chest.nbt`, so breaking a chest loses nothing. Only one Minecraft can have it open at a time, so
nothing can be taken out twice.

## Limits

- Emulation runs on the client of the player who switches the console on. Other players on a server see the television,
  but not the picture.
- Only one console runs at a time, with one player, on keyboard and mouse.
- The Nintendo 64 is rendered on the processor. Cores that need the graphics card do not work.

## Development

You need Java 25. If Gradle does not find your JDK, add its path in `gradle.properties`.

```sh
./gradlew runClient        # start Minecraft with the mod
./gradlew build            # build the mod jar into build/libs/
```

| Path | Contents |
|---|---|
| `src/main` | blocks, items, world chest and rifts; also runs on a server |
| `src/client/.../libretro` | the binding to libretro cores through Java's foreign function API, independent of Minecraft |
| `src/client/.../client/emu` | what the mod knows about each console, a running console, the game library |
| `src/client/.../client/pc` | the PC: starting the second Minecraft, the shared memory, the host's and the guest's side |
| `src/client/.../client` | picture, sound, block canvas and screens |
| `src/gametest` | tests that play in the real game |
| `tools/make_resources.py` | generates textures, models, recipes and loot tables (needs Pillow) |
| `tools/make_demo_rom.py` | writes a small Game Boy program for tests and pictures |
| `docs` | the project page |

A new console needs an entry in `ConsoleType` and `ConsoleSystem`, a texture and an ingredient in
`tools/make_resources.py`, and names in the language files.

### Releases

Set `version` in `gradle.properties`, write `.github/release-notes.md` and push a tag such as `v0.1.0`. GitHub then
builds the mod and prepares the release as a draft.

### Tests

`./gradlew runClientGameTest` starts the real game and puts screenshots into
`build/run/clientGameTest/screenshots/`. `./gradlew runProductionGameTest`
runs the same tests with the finished jar, started the way the launcher does it. Environment variables choose what else
is tested:

| Variable | Effect |
|---|---|
| `CRTCONSOLE_TEST_HOME` | a `crtconsole` folder with `cores`, `roms` and `system` to use |
| `CRTCONSOLE_TEST_GAMES` | games to play on the televisions, as `SNES=title;NINTENDO_64=title` |
| `CRTCONSOLE_TEST_CANVAS` | Game Boy games to play on the canvas, separated by `;` |
| `CRTCONSOLE_TEST_PC` | tests only the PC: `1` for the basics, `nested`, `rift`, `resume` or `windows` for more |
| `CRTCONSOLE_SHOWCASE` | takes the pictures for the project page into this folder; with `CRTCONSOLE_FILM=1` the scenes that `tools/make_films.sh` turns into GIFs and videos |

## License

[MIT](LICENSE). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
