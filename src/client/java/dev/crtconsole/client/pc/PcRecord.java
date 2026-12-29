package dev.crtconsole.client.pc;

import dev.crtconsole.CrtConsole;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * What it takes to go on where the player stopped: a file in the folder of a world that says which
 * PC was on, with which world on it, and whether the player was in there. It is there as long as
 * the PC is on, so after a crash as well.
 *
 * @param world the folder of the world open on the PC, or empty if none was
 * @param pid the process of the second Minecraft, which may still be saving when this one starts again
 */
record PcRecord(BlockPos pos, ResourceKey<Level> dimension, String world, boolean travelling, long pid) {
	private static final String FILE = "crtconsole_pc.properties";

	/** Returns null if no PC was on in this world. */
	static @Nullable PcRecord read(Path worldFolder) {
		Path file = worldFolder.resolve(FILE);
		if (!Files.exists(file)) {
			return null;
		}
		try (Reader in = Files.newBufferedReader(file)) {
			Properties p = new Properties();
			p.load(in);
			return new PcRecord(
				new BlockPos(Integer.parseInt(p.getProperty("x")), Integer.parseInt(p.getProperty("y")), Integer.parseInt(p.getProperty("z"))),
				ResourceKey.create(Registries.DIMENSION, Identifier.parse(p.getProperty("dimension"))),
				p.getProperty("world", ""), Boolean.parseBoolean(p.getProperty("travelling")), Long.parseLong(p.getProperty("pid", "-1")));
		} catch (IOException | RuntimeException e) {
			CrtConsole.LOGGER.warn("Cannot read {}", file, e);
			return null;
		}
	}

	void write(Path worldFolder) {
		Properties p = new Properties();
		p.setProperty("x", "" + pos.getX());
		p.setProperty("y", "" + pos.getY());
		p.setProperty("z", "" + pos.getZ());
		p.setProperty("dimension", dimension.identifier().toString());
		p.setProperty("world", world);
		p.setProperty("travelling", "" + travelling);
		p.setProperty("pid", "" + pid);
		try (Writer out = Files.newBufferedWriter(worldFolder.resolve(FILE))) {
			p.store(out, null);
		} catch (IOException e) {
			CrtConsole.LOGGER.warn("Cannot note the state of the PC", e);
		}
	}

	static void delete(Path worldFolder) {
		try {
			Files.deleteIfExists(worldFolder.resolve(FILE));
		} catch (IOException e) {
			CrtConsole.LOGGER.warn("Cannot forget the state of the PC", e);
		}
	}
}
