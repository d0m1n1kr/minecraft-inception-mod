package dev.crtconsole.client.pc;

import dev.crtconsole.chest.WorldChest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Starts the second Minecraft: this process's own command line again, with a game folder of its
 * own, a small window size and the link to this process.
 */
final class PcProcess {
	private static final String MEMORY = "-Xmx2G";
	/** Start options that would send the guest straight into a world or server. */
	private static final List<String> DROPPED = List.of("--quickPlaySingleplayer", "--quickPlayMultiplayer", "--quickPlayRealms");
	/** What the guest's settings start with; the rest is copied from the player's own. The player may change them in the guest. */
	private static final Map<String, String> SETTINGS = Map.of("fullscreen", "false", "enableVsync", "false", "maxFps", "30",
		"renderDistance", "6", "simulationDistance", "5", "guiScale", "2", "pauseOnLostFocus", "false", "onboardAccessibility", "false");

	private PcProcess() {
	}

	/**
	 * @param world the folder of the world to open right away, or empty for the title screen
	 */
	static Process start(Path hostFolder, Path guestFolder, Path linkFile, String world) throws IOException {
		ProcessHandle.Info self = ProcessHandle.current().info();
		String java = self.command().orElseThrow(() -> new IOException("This system does not tell how Minecraft was started"));
		String[] arguments = self.arguments().orElseThrow(() -> new IOException("This system does not tell how Minecraft was started"));
		Files.createDirectories(guestFolder);
		writeSettings(hostFolder.resolve("options.txt"), guestFolder.resolve("options.txt"));

		ProcessBuilder builder = new ProcessBuilder(command(java, arguments, hostFolder, guestFolder, linkFile, world));
		builder.directory(guestFolder.toFile());
		// No icon in the Dock, and the player's window keeps the focus.
		builder.environment().put("SDL_MAC_BACKGROUND_APP", "1");
		// The guest writes its own logs/latest.log.
		builder.redirectErrorStream(true).redirectOutput(guestFolder.resolve("output.log").toFile());
		return builder.start();
	}

	/** Never log the result: a launcher passes the player's access token as an argument. */
	private static List<String> command(String java, String[] arguments, Path hostFolder, Path guestFolder, Path linkFile, String world) {
		List<String> command = new ArrayList<>();
		command.add(java);
		command.add("-D" + PcGuest.PROPERTY + "=" + linkFile);
		command.add("-D" + PcGuest.HOST_PROPERTY + "=" + ProcessHandle.current().pid());
		command.add("-Dfabric.modsFolder=" + hostFolder.resolve("mods"));
		command.add("-D" + PcGuest.DEPTH_PROPERTY + "=" + (PcGuest.depth() + 1));
		command.add("-D" + WorldChest.FOLDER_PROPERTY + "=" + WorldChest.folder());
		boolean memorySet = false;
		for (int i = 0; i < arguments.length; i++) {
			String argument = arguments[i];
			if (argument.startsWith("-Xmx")) {
				command.add(MEMORY);
				memorySet = true;
			} else if (DROPPED.contains(argument) || argument.equals("--gameDir") || argument.equals("--width") || argument.equals("--height")) {
				i++; // and its value
			} else if (!argument.equals("--fullscreen") && !argument.startsWith("-Dfabric.client.gametest")
					&& !argument.startsWith("-Dcrtconsole.pc.") && !argument.startsWith("-Dfabric.modsFolder=")) {
				command.add(argument);
			}
		}
		if (!memorySet) {
			command.add(1, MEMORY);
		}
		command.addAll(List.of("--gameDir", guestFolder.toString(), "--width", "" + PcLink.WIDTH, "--height", "" + PcLink.HEIGHT));
		if (!world.isEmpty()) {
			command.addAll(List.of("--quickPlaySingleplayer", world));
		}
		return command;
	}

	private static void writeSettings(Path hostFile, Path guestFile) throws IOException {
		if (Files.exists(guestFile)) {
			return;
		}
		List<String> lines = new ArrayList<>();
		if (Files.exists(hostFile)) {
			for (String line : Files.readAllLines(hostFile)) {
				if (!SETTINGS.containsKey(line.split(":", 2)[0])) {
					lines.add(line);
				}
			}
		}
		SETTINGS.forEach((key, value) -> lines.add(key + ":" + value));
		Files.write(guestFile, lines);
	}
}
