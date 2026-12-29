package dev.crtconsole;

/** The kinds of console the mod has a television for. */
public enum ConsoleType {
	SNES("snes"),
	NES("nes"),
	GAME_BOY("gb"),
	GAME_BOY_ADVANCE("gba"),
	NINTENDO_64("n64"),
	NINTENDO_DS("nds"),
	MEGA_CD("megacd"),
	ATARI_7800("a7800");

	private final String id;

	ConsoleType(String id) {
		this.id = id;
	}

	/** The short name used in block ids, translation keys and folder names. */
	public String id() {
		return id;
	}
}
