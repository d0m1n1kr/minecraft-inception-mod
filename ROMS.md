# Eigene Spiele einrichten

Der Mod enthält keine Spiele, keine Emulator-Kerne und keine BIOS-Dateien. Mit eigenen ROMs richtest du ihn in
drei Schritten ein. Verwende nur Spiele, die du auch benutzen darfst, zum Beispiel Kopien deiner eigenen Module.

Für die Block-Leinwand brauchst du dasselbe wie für den Game Boy. PC, Risse und Weltenkiste funktionieren ohne
ROMs.

## 1. Den Ordner finden

Alles kommt in den Ordner `crtconsole` in deinem Minecraft-Spielordner. Fehlt er, leg ihn an.

| So startest du Minecraft | Ordner |
|---|---|
| Launcher, Windows | `%APPDATA%\.minecraft\crtconsole` |
| Launcher, macOS | `~/Library/Application Support/minecraft/crtconsole` |
| Launcher, Linux | `~/.minecraft/crtconsole` |
| aus dem Quellcode (`./gradlew runClient`) | `run/crtconsole` im Projektordner |

Hast du im Launcher für das Profil einen anderen Spielordner eingestellt, gilt der.

## 2. Die Spiele hineinlegen

Jede Konsole hat ihren eigenen Ordner unter `crtconsole/roms`:

```
crtconsole/
├── roms/
│   ├── snes/      Super Nintendo          .sfc .smc .swc .fig   (auch .zip .7z)
│   ├── nes/       NES                     .nes .unf             (auch .zip .7z)
│   ├── gb/        Game Boy und Color      .gb .gbc              (auch .zip .7z)
│   ├── gba/       Game Boy Advance        .gba                  (auch .zip .7z)
│   ├── n64/       Nintendo 64             .n64 .z64 .v64        (auch .zip .7z)
│   ├── nds/       Nintendo DS             .nds                  (entpackt)
│   ├── megacd/    Sega Mega-CD            .cue mit allen Spurdateien, oder .chd
│   └── a7800/     Atari 7800              .a78                  (auch .zip .7z)
├── cores/         die Emulator-Kerne, siehe Schritt 3
└── system/        BIOS-Dateien, nur für das Mega-CD
```

- Unterordner sind erlaubt, ebenso Verknüpfungen (Symlinks) auf eine vorhandene Sammlung.
- Den Ordner einer Konsole legt der Mod auch selbst an, sobald du ihren Fernseher das erste Mal anklickst.
- Neue Spiele erscheinen beim nächsten Anklicken des Fernsehers, ohne Neustart.

## 3. Die Emulator-Kerne herunterladen

Jede Konsole braucht einen Kern vom [libretro-Buildbot](https://buildbot.libretro.com/nightly/). Du brauchst nur
die für deine Konsolen.

| System | Download-Ordner | Endung |
|---|---|---|
| Windows | [windows/x86_64/latest](https://buildbot.libretro.com/nightly/windows/x86_64/latest/) | `.dll` |
| macOS, Apple Silicon | [apple/osx/arm64/latest](https://buildbot.libretro.com/nightly/apple/osx/arm64/latest/) | `.dylib` |
| macOS, Intel | [apple/osx/x86_64/latest](https://buildbot.libretro.com/nightly/apple/osx/x86_64/latest/) | `.dylib` |
| Linux | [linux/x86_64/latest](https://buildbot.libretro.com/nightly/linux/x86_64/latest/) | `.so` |

| Konsole | Datei |
|---|---|
| Super Nintendo | `snes9x_libretro` |
| NES | `fceumm_libretro` |
| Game Boy, Block-Leinwand | `gambatte_libretro` |
| Game Boy Advance | `mgba_libretro` |
| Nintendo 64 | `mupen64plus_next_libretro` |
| Nintendo DS | `desmume_libretro` |
| Mega-CD | `genesis_plus_gx_libretro` |
| Atari 7800 | `prosystem_libretro` |

Entpacke die heruntergeladene Zip-Datei und leg die Datei darin nach `crtconsole/cores`, ohne sie umzubenennen, zum
Beispiel `crtconsole/cores/snes9x_libretro.dll`.

**macOS** blockiert Kerne, die mit dem Browser geladen wurden. Das hebst du im Terminal auf:

```sh
xattr -d com.apple.quarantine ~/Library/"Application Support"/minecraft/crtconsole/cores/*.dylib
```

**Mega-CD:** Zusätzlich gehören die BIOS-Dateien `bios_CD_E.bin` (Europa), `bios_CD_U.bin` (USA) und
`bios_CD_J.bin` (Japan) nach `crtconsole/system`. Du brauchst die für die Region deiner Spiele.

## Spielen

Stell den Fernseher der Konsole auf, klick ihn rechts an, tipp einen Teil des Namens und drück Enter. Die Tasten
werden beim Start eingeblendet und stehen in der [README](README.md#tasten-beim-spielen).

Deine Spielstände liegen in `crtconsole/saves`. Sichere diesen Ordner, wenn du umziehst.

## Wenn etwas nicht klappt

| Meldung oder Problem | Lösung |
|---|---|
| „No … games yet“ | Die Spiele liegen im falschen Ordner. Die Meldung nennt den richtigen. |
| „The … core is missing“ | Der Kern fehlt in `cores` oder heißt anders. Die Meldung nennt den erwarteten Namen. |
| „Could not load libretro core“ | Der Kern passt nicht zu deinem System, oder macOS blockiert ihn (siehe oben). |
| „contains no … game“ | Im Archiv ist keine Datei mit einer passenden Endung. |
| „does not accept“ | Der Kern kennt dieses Spiel nicht, oder die Datei ist beschädigt. |

Getestet ist der Mod bisher nur auf einem Mac mit Apple Silicon.
