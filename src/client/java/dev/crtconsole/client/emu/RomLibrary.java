package dev.crtconsole.client.emu;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.jspecify.annotations.Nullable;

/**
 * The games of one console in a folder and its subfolders. A game is a ROM file or, for consoles
 * with small games, a zip or 7z archive with ROM files in it. Archives are not opened to list
 * them, so an archive without a game shows up and fails to load.
 *
 * <p>Collections often pack every known copy of a game into one archive, marked in the file name:
 * "[!]" for a verified copy, other brackets for bad copies, hacks and translations. Of several
 * games in an archive the best copy is played.
 */
public final class RomLibrary {
	/** One game: its name to show and the file it is in. */
	public record Entry(String title, Path file) {
	}

	private static final int MAX_PACKED_ROM_BYTES = 128 << 20;

	private final Path folder;
	private final ConsoleSystem system;

	public RomLibrary(Path folder, ConsoleSystem system) {
		this.folder = folder;
		this.system = system;
	}

	public Path folder() {
		return folder;
	}

	/** All games, sorted by title. Creates the folder if it is missing. */
	public List<Entry> list() throws IOException {
		Files.createDirectories(folder);
		List<Entry> entries = new ArrayList<>();
		try (Stream<Path> files = Files.walk(folder, 6, FileVisitOption.FOLLOW_LINKS)) {
			files.filter(Files::isRegularFile).forEach(file -> {
				String name = file.getFileName().toString();
				if (system.plays(name) || system.gamesInArchives() && (isZip(name) || is7z(name))) {
					entries.add(new Entry(name.substring(0, name.lastIndexOf('.')), file));
				}
			});
		}
		entries.sort(Comparator.comparing(Entry::title, String.CASE_INSENSITIVE_ORDER));
		return entries;
	}

	/** Gets a game ready to play, out of the archive if it is in one. */
	public Rom read(Entry entry) throws IOException {
		Path file = entry.file();
		String name = file.getFileName().toString();
		if (isZip(name)) {
			return readZip(file);
		}
		if (is7z(name)) {
			return read7z(file);
		}
		return Rom.ofFile(file);
	}

	private Rom readZip(Path file) throws IOException {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			ZipEntry best = null;
			for (ZipEntry candidate : Collections.list(zip.entries())) {
				if (!candidate.isDirectory() && isBetter(candidate.getName(), best == null ? null : best.getName())) {
					best = candidate;
				}
			}
			if (best == null) {
				throw noGame(file);
			}
			try (InputStream in = zip.getInputStream(best)) {
				return packedRom(best.getName(), in);
			}
		}
	}

	private Rom read7z(Path file) throws IOException {
		try (SevenZFile archive = SevenZFile.builder().setPath(file).get()) {
			SevenZArchiveEntry best = null;
			for (SevenZArchiveEntry candidate : archive.getEntries()) {
				if (!candidate.isDirectory() && isBetter(candidate.getName(), best == null ? null : best.getName())) {
					best = candidate;
				}
			}
			if (best == null) {
				throw noGame(file);
			}
			try (InputStream in = archive.getInputStream(best)) {
				return packedRom(best.getName(), in);
			}
		}
	}

	private Rom packedRom(String path, InputStream in) throws IOException {
		String name = fileName(path);
		byte[] data = in.readNBytes(MAX_PACKED_ROM_BYTES + 1);
		if (data.length > MAX_PACKED_ROM_BYTES) {
			throw new IOException(name + " is too large for a " + system.name() + " game");
		}
		return Rom.ofData(name, data);
	}

	private IOException noGame(Path archive) {
		return new IOException(archive.getFileName() + " contains no " + system.name() + " game");
	}

	/** Whether a file in an archive is a game and a better copy of it than the best one found so far. */
	private boolean isBetter(String path, @Nullable String bestSoFar) {
		String name = fileName(path);
		return system.plays(name) && (bestSoFar == null || quality(name) > quality(fileName(bestSoFar)));
	}

	/** Ranks the copies of a game by the marks collections put into file names. */
	static int quality(String fileName) {
		String name = fileName.toLowerCase(Locale.ROOT);
		int quality = 0;
		if (name.contains("[!]")) {
			quality += 100; // verified good copy
		} else if (!name.contains("[")) {
			quality += 50; // no remark at all
		}
		if (name.contains("(u)") || name.contains("(usa") || name.contains("(ue)") || name.contains("(jue)") || name.contains("(w)") || name.contains("(world")) {
			quality += 10;
		} else if (name.contains("(e)") || name.contains("(europe")) {
			quality += 8;
		}
		return quality;
	}

	private static String fileName(String pathInArchive) {
		return pathInArchive.substring(Math.max(pathInArchive.lastIndexOf('/'), pathInArchive.lastIndexOf('\\')) + 1);
	}

	private static boolean isZip(String name) {
		return name.toLowerCase(Locale.ROOT).endsWith(".zip");
	}

	private static boolean is7z(String name) {
		return name.toLowerCase(Locale.ROOT).endsWith(".7z");
	}
}
