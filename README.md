# CRT Console

Ein Fabric-Mod für Minecraft 26.4.1: alte Röhrenfernseher mit Spielkonsole als Block. Die Konsolen spielen
echte Spiele. Die Emulation übernehmen libretro-Kerne, die der Mod als native Bibliotheken lädt; das Bild
erscheint auf dem Fernseher in der Welt, der Ton kommt vom Block.

Dazu gibt es eine riesige Leinwand aus Blöcken für den Game Boy, einen PC, auf dem ein zweites Minecraft läuft, Risse,
durch die man zwischen beiden Spielen wechselt, und eine Kiste mit demselben Inhalt in allen Welten.

**Spiele, Emulator-Kerne und BIOS-Dateien sind nicht enthalten.** Wohin du deine eigenen legst, steht in der
[Anleitung für eigene Spiele](ROMS.md).

## Konsolen

| Konsole | Ordner | Kern | Spieldateien |
|---|---|---|---|
| Super Nintendo | `snes` | `snes9x` | `.sfc` `.smc` `.swc` `.fig`, auch in zip/7z |
| Nintendo Entertainment System | `nes` | `fceumm` | `.nes` `.unf`, auch in zip/7z |
| Game Boy und Game Boy Color | `gb` | `gambatte` | `.gb` `.gbc`, auch in zip/7z |
| Game Boy Advance | `gba` | `mgba` | `.gba`, auch in zip/7z |
| Nintendo 64 | `n64` | `mupen64plus_next` | `.n64` `.z64` `.v64`, auch in zip/7z |
| Nintendo DS | `nds` | `desmume` | `.nds` |
| Sega Mega-CD | `megacd` | `genesis_plus_gx` | `.cue` (mit den Spurdateien daneben), `.chd`; auch Mega-Drive-Module `.md` `.gen` `.smd` |
| Atari 7800 | `a7800` | `prosystem` | `.a78`, auch in zip/7z |

Liegen in einem Archiv mehrere Fassungen eines Spiels, wird die beste genommen: zuerst eine als geprüft
markierte (`[!]`), sonst eine ohne Vermerk.

## Block-Leinwand

Die „Block-Leinwand (Game Boy)“ zeigt das Bild als riesige Wand aus Blöcken am Himmel, ein Block je Pixel
(160 × 144). Die hellste Graustufe bleibt leer, der Himmel ist der Hintergrund. Game-Boy-Color-Spiele werden
nach Helligkeit in die vier Stufen umgerechnet.

- Die Wand schwebt 112 Blöcke hinter dem Block, ab 8 Blöcken über ihm. Beim Start dreht sich der Blick dorthin.
- Die Sichtweite sollte mindestens 10 Chunks betragen. Berge im Weg verdecken einen Teil des Bilds: Die Wand
  ersetzt nur Luft.
- Die Blöcke gibt es nur im Client des Spielers. Sie werden nicht gespeichert, haben keine Kollision und
  verschwinden beim Ausschalten.
- Die beiden dunkleren Stufen sind zwei Blöcke dick, damit das Bild Tiefe bekommt.
- Nach Esc bringt ein Klick (links oder rechts) irgendwo auf das Bild zurück ins Spiel, auch aus der Ferne.
- Das Bild wechselt 20-mal pro Sekunde, das Spiel läuft normal schnell.
- Die Leinwand benutzt Kern, Spiele und Speicherstände des Game Boy.

## PC

Auf dem Block „PC“ läuft ein zweites, echtes Minecraft (Prototyp). Rechtsklick fährt ihn hoch, dann gehen
Tastatur und Maus an das zweite Spiel. **F10** wechselt zwischen Spielen auf dem Monitor in der
Welt und großem Bild. Auf dem Monitor bleibt die Kamera, wie sie ist: Zum Lesen nah davorstellen. **F12** steht vom PC auf, er läuft weiter und zeigt sein Bild auf dem
Monitor. Aus geht er über „Spiel beenden“ im zweiten Spiel, durch Abbauen oder beim Verlassen der Welt.

- Das zweite Minecraft ist ein eigener Prozess ohne Fenster (800 × 600, 30 Bilder pro Sekunde, bis 2 GB
  Java-Speicher). Sein Spielordner ist `crtconsole/pc/`, mit eigenen Welten und Einstellungen; beim ersten Start
  werden die Einstellungen des Spielers übernommen und für wenig Last angepasst.
- Es läuft nur das Spiel, in dem der Spieler gerade ist: Wer vom PC aufsteht, hält das innere an. Wer durch einen Riss
  hineingeht, hält das äußere an, und es wird dann auch nicht mehr gezeichnet.
- Ein PC im PC geht auch, höchstens zwei Ebenen tief. **Umschalt+F10** und **Umschalt+F12** gelten
  für den inneren PC.
- Sein Ton kommt vom Block und wird mit der Entfernung leiser (bis 16 Blöcke, Regler „Jukebox/Notenblöcke“).
- Wenn er nicht startet, steht der Grund in `crtconsole/pc/output.log`.
- Getestet nur auf macOS. Unter Windows verrät Java die eigene Startzeile meist nicht, dort startet er nicht.

## Weltenkiste

Alle Weltenkisten haben denselben Inhalt: in jeder Welt dieses Spielordners und im Minecraft auf dem PC. So
kommen Gegenstände von einem Spiel ins andere. Rezept: Truhe in der Mitte, Enderperlen an den vier Seiten,
Obsidian in den Ecken.

- Der Inhalt liegt in `crtconsole/world_chest.nbt`, nicht in einer Welt. Wer eine Kiste abbaut, verliert nichts.
- Nur ein Minecraft kann sie gleichzeitig offen haben, damit nichts doppelt herauskommt.
- Gegenstände, die eine Welt nicht kennt (anderer Mod, anderes Datenpaket), bleiben unsichtbar in der Datei und
  erscheinen wieder, wo es sie gibt.
- Trichter kommen nicht an den Inhalt. Auf einem Server teilen sich alle Spieler dieselbe Kiste.

## Risse

Ein Riss verbindet das Minecraft außen mit dem auf dem PC. Wer hineingeht, kommt im anderen Spiel an denselben
Koordinaten heraus, mit allem, was er bei sich hat. Die Anzeige wechselt, das verlassene Spiel steht still. Durch
einen Riss geht es zurück.

- **Lila** Risse führen hinein, zum Spiel auf dem PC. **Goldene** führen hinaus, zum Spiel außen herum. Im mittleren
  von drei Spielen gibt es beide.
- Beide Spiele brauchen eine offene Einzelspieler-Welt. Sonst führt der Riss ins Leere.
- Neben dem PC öffnet sich ein dauerhafter Riss, sobald dort eine Welt offen ist. Weitere öffnen sich zufällig in
  der Nähe des Spielers (im Schnitt alle 5 Minuten, `RiftSpawner`) und schließen sich nach 3 Minuten.
- Ein **Riss-Splitter** (Enderperle, Amethystscherbe und Redstone, beliebig angeordnet) öffnet dort, wo man ihn
  benutzt, für 3 Minuten einen Riss: nach innen, mit Schleichen nach außen. Gibt es nur in einer Richtung eine offene
  Welt, führt er dorthin. Jeder Riss führt genau ein Spiel weiter.
- Der Reisende übernimmt die Figur des Zielspiels. Was sie bei sich hatte, wird beiseitegelegt. Geht er wieder,
  bekommt sie es zurück und steht wieder an ihrem alten Platz.
- Wer eine Welt schließt oder das Spiel beendet, während der PC läuft, macht beim nächsten Öffnen dieser Welt dort
  weiter: Der PC startet von selbst mit derselben Welt, und wer drüben war, ist wieder drüben. Notiert ist das in
  `crtconsole_pc.properties` im Ordner der Welt.
- Wer drüben stirbt, wacht zu Hause auf, wo er in den Riss gegangen ist. Seine Sachen bleiben am Ort des Todes
  liegen (mit `keepInventory` kommen sie mit). Auch in Hardcore-Welten lebt die Figur drüben weiter.
- Leben, Hunger und Erfahrung reisen nicht mit, der Spielmodus ist der des Zielspiels.
- Am Ziel wird nötigenfalls Platz geschaffen oder ein kleiner Boden aus Obsidian gesetzt. Lava
  wird mit Obsidian ferngehalten. Kisten und Grundgestein
  bleiben unberührt, dann liegt der Ausgang darüber.
- Stürzt ein Spiel während des Übergangs ab, bekommt der Spieler seine Sachen beim nächsten Betreten zurück
  (`crtconsole/rift.nbt`).

## Voraussetzungen

- Java 25 (für Gradle und das Spiel). Der Pfad zum Homebrew-JDK steht in `gradle.properties`.
- Die libretro-Kerne für das eigene Betriebssystem, z. B. `snes9x_libretro.dylib`, vom
  [libretro-Buildbot](https://buildbot.libretro.com/nightly/). Sie gehören nicht zum Mod. Einige (snes9x,
  genesis_plus_gx) dürfen nicht kommerziell verwendet werden.
- Eigene Spiele. Sie gehören nicht zum Mod, siehe [ROMS.md](ROMS.md).
- Für das Mega-CD die BIOS-Dateien `bios_CD_E.bin`, `bios_CD_U.bin` und `bios_CD_J.bin`.

## Ordner

Alles liegt im Spielordner unter `crtconsole/` (bei `./gradlew runClient` ist das `run/crtconsole/`):

| Ordner | Inhalt |
|---|---|
| `cores/` | die libretro-Kerne |
| `roms/<Konsole>/` | die Spiele je Konsole, auch in Unterordnern oder als Verknüpfung auf einen anderen Ordner |
| `saves/<Konsole>/` | Batteriespeicher (`.srm`) und Schnellspeicherstände (`.state`) je Spiel |
| `system/` | BIOS-Dateien |
| `cache/` | entpackte Spiele für Kerne, die nur aus Dateien laden |

## Bauen und starten

```sh
./gradlew build            # Mod-Jar nach build/libs/
./gradlew runClient        # Minecraft mit dem Mod starten
```

Im Spiel: Die Fernseher liegen im Kreativ-Inventar auf der eigenen Seite „Spielkonsolen“ (mit Fabric auf
der zweiten Seite der Reiter) und lassen sich craften. Platzieren, rechts anklicken, Spiel auswählen, Enter.

Rezept: oben drei Eisenbarren; Mitte Glasscheibe, Zutat der Konsole, Eisenbarren; unten drei Bretter.
Die Zutaten stehen in `tools/make_resources.py`.

## Tasten beim Spielen

Die Tasten gelten nach ihrer Lage auf der Tastatur, nicht nach der Beschriftung. I J K L liegen wie die vier
Knöpfe rechts auf einem Gamepad; welcher Knopf der Konsole das ist, blendet das Spiel beim Start ein.

| Taste | Funktion |
|---|---|
| Pfeiltasten oder WASD | Steuerkreuz |
| I, J, K, L | die vier Knöpfe (SNES: X, Y, B, A) |
| Q, E (auch U, O) | Schultertasten L, R |
| Enter, rechte Umschalttaste | Start, Select |
| Tab | großes Bild ein/aus |
| F5, F8 | Stand speichern, laden |
| F9, F10 | Reset, ausschalten |
| Esc | Gamepad weglegen; die Konsole läuft weiter |

Nintendo 64: WASD ist der Analogstick, die Pfeiltasten sind die C-Tasten, T F G H das Steuerkreuz, K ist A,
J ist B, die Leertaste Z.

Nintendo DS: Die Maus ist der Stift auf dem unteren Bildschirm, im großen Bild.

## Test

`./gradlew runClientGameTest` startet das echte Spiel, stellt die Fernseher auf, schaltet die Konsolen ein
und legt Screenshots unter `build/run/clientGameTest/screenshots/` ab. Kerne und Spiele kommen über zwei
Umgebungsvariablen, ohne sie werden nur die Blöcke geprüft:

```sh
CRTCONSOLE_TEST_HOME=$PWD/run/crtconsole \
CRTCONSOLE_TEST_GAMES="SNES=Super Mario World;NINTENDO_64=Super Mario 64" \
./gradlew runClientGameTest
```

`CRTCONSOLE_TEST_CANVAS="Tetris (World);Super Mario Land (World)"` spielt zusätzlich diese Spiele auf der
Block-Leinwand.

`CRTCONSOLE_TEST_PC=1` testet stattdessen nur den PC: Er legt im zweiten Minecraft eine Welt an, läuft und
sieht sich um. `CRTCONSOLE_TEST_PC=rift` prüft die Reise durch den Riss und zurück.

## Aufbau

- `src/main` – die Blöcke, ihre Items und die Inventarseite; läuft auch auf dem Server.
- `src/client/.../libretro` – die Anbindung an einen libretro-Kern über Javas Foreign Function API,
  ohne Abhängigkeit zu Minecraft.
- `src/client/.../client/emu` – was der Mod über jede Konsole weiß, eine eingeschaltete Konsole (eigener
  Thread, Takt, Speicherstände) und die Spielebibliothek.
- `src/client/.../client` – Bild als Textur, Ton über OpenAL, Zeichnen auf dem Block, die Bildschirme.
- `src/client/.../client/pc` – der PC: Start des zweiten Minecrafts, der gemeinsame Speicher für Bild und
  Eingaben (`PcLink`), die Seite des Spielers (`PcManager`, `PcScreen`) und die des zweiten Spiels (`PcGuest`).
- `tools/make_resources.py` – erzeugt Texturen, Modelle, Rezepte und Beutetabellen je Konsole.

Eine weitere Konsole braucht einen Eintrag in `ConsoleType` und `ConsoleSystem`, eine Textur und Zutat in
`tools/make_resources.py` und die Namen in den Sprachdateien.

## Grenzen

- Die Emulation läuft nur beim Spieler, der die Konsole einschaltet. Andere Spieler auf einem Server
  sehen den Fernseher, aber nicht das Bild.
- Es läuft höchstens eine Konsole gleichzeitig, weil ein libretro-Kern nur ein Spiel je Prozess kann.
- Nur Tastatur und Maus, nur das erste Gamepad der Konsole.
- Das Nintendo 64 wird auf dem Prozessor gerendert, weil der Mod einem Kern keinen Grafikkontext geben
  kann. Das ist genau, aber rechenintensiv.
- Kerne, die zwingend die Grafikkarte brauchen, laufen nicht.
