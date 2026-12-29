package dev.crtconsole.client.emu;

import dev.crtconsole.ConsoleType;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What the mod knows about a kind of console: which games it plays, which libretro core emulates
 * it and how that core is set up, and what the player holds in the hands.
 *
 * @param coreOptions settings of the core by their libretro names; others keep the core's default
 * @param gamesInArchives whether zip and 7z archives in the games folder count as games; false for
 *     consoles whose games are several files or too large to unpack into memory
 * @param touchScreen whether the picture includes a screen to be touched with a pen
 */
public record ConsoleSystem(ConsoleType type, String name, String coreName, Set<String> romExtensions,
		Map<String, String> coreOptions, Controls controls, boolean gamesInArchives, boolean touchScreen) {
	/** What the player holds. */
	public enum Controls {
		/** A joypad with a control pad and buttons. */
		PAD,
		/** A controller steered mainly by an analog stick, with a second group of four direction buttons. */
		STICK
	}

	public static ConsoleSystem of(ConsoleType type) {
		return switch (type) {
			case SNES -> pad(type, "Super Nintendo", "snes9x", "sfc", "smc", "swc", "fig");
			case NES -> pad(type, "Nintendo Entertainment System", "fceumm", "nes", "unf", "unif");
			case GAME_BOY -> pad(type, "Game Boy", "gambatte", "gb", "gbc", "dmg");
			case GAME_BOY_ADVANCE -> pad(type, "Game Boy Advance", "mgba", "gba");
			case NINTENDO_64 -> new ConsoleSystem(type, "Nintendo 64", "mupen64plus_next_libretro", Set.of("n64", "z64", "v64"),
				// The core draws with the graphics card by default, which needs a drawing context that
				// only a full libretro frontend can hand over. Angrylion computes the picture on the
				// processor instead.
				Map.of("mupen64plus-rdp-plugin", "angrylion", "mupen64plus-rsp-plugin", "cxd4",
					"mupen64plus-cpucore", "cached_interpreter", "mupen64plus-angrylion-vioverlay", "Filtered"),
				Controls.STICK, true, false);
			case NINTENDO_DS -> new ConsoleSystem(type, "Nintendo DS", "desmume_libretro", Set.of("nds"),
				// The pen is "the mouse" to this core; "touch" makes it take the place the frontend names
				// instead of following mouse movements.
				Map.of("desmume_pointer_mouse", "enabled", "desmume_pointer_type", "touch"),
				Controls.PAD, false, true);
			case MEGA_CD -> new ConsoleSystem(type, "Sega Mega-CD", "genesis_plus_gx_libretro", Set.of("cue", "chd", "m3u", "md", "gen", "smd"),
				Map.of(), Controls.PAD, false, false);
			case ATARI_7800 -> pad(type, "Atari 7800", "prosystem", "a78");
		};
	}

	private static ConsoleSystem pad(ConsoleType type, String name, String core, String... extensions) {
		return new ConsoleSystem(type, name, core + "_libretro", Set.of(extensions), Map.of(), Controls.PAD, true, false);
	}

	/** Whether a file with this name is a game for this console. */
	public boolean plays(String fileName) {
		int dot = fileName.lastIndexOf('.');
		return dot >= 0 && romExtensions.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
	}

	/** The file name of the core on this operating system, such as snes9x_libretro.dylib. */
	public String coreFileName() {
		String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
		String extension = os.contains("mac") ? ".dylib" : os.contains("win") ? ".dll" : ".so";
		return coreName + extension;
	}
}
