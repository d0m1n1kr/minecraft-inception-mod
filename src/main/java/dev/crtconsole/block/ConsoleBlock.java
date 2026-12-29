package dev.crtconsole.block;

import dev.crtconsole.ConsoleType;

/** A block with a console that a player can switch on by using it. */
public interface ConsoleBlock {
	/** The kind of console in this block. */
	ConsoleType console();
}
