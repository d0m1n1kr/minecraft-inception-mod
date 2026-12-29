package dev.crtconsole.client.emu;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

/**
 * A game ready to be put into a console: either a file on disk or the contents of a file that was
 * packed in an archive.
 *
 * @param fileName the game's file name; cores tell the kind of game by its extension
 * @param file the game's own file, or null if it came out of an archive
 * @param data the game's contents, or null if it has a file of its own and was not read yet
 */
public record Rom(String fileName, @Nullable Path file, byte @Nullable [] data) {
	static Rom ofFile(Path file) {
		return new Rom(file.getFileName().toString(), file, null);
	}

	static Rom ofData(String fileName, byte[] data) {
		return new Rom(fileName, null, data);
	}

	/** The file name without its extension, as a name for the game's save files. */
	public String baseName() {
		int dot = fileName.lastIndexOf('.');
		return dot > 0 ? fileName.substring(0, dot) : fileName;
	}

	/** The game's contents. */
	public byte[] bytes() throws IOException {
		return data != null ? data : Files.readAllBytes(file);
	}
}
