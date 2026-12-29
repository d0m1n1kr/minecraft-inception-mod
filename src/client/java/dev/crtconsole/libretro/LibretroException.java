package dev.crtconsole.libretro;

/** A libretro core could not be loaded, or it refused what it was asked to do. */
public class LibretroException extends RuntimeException {
	public LibretroException(String message) {
		super(message);
	}

	public LibretroException(String message, Throwable cause) {
		super(message, cause);
	}
}
