package dev.crtconsole.client.pc;

import dev.crtconsole.chest.WorldChest;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Starts the second Minecraft: this process's own command line again, with a game folder of its
 * own, a small window size and the link to this process.
 */
final class PcProcess {
	private static final String MEMORY = "-Xmx2G";
	private static final String KNOT = "net.fabricmc.loader.impl.launch.knot.KnotClient";
	private static final String DEVELOPMENT_MAIN = "net.fabricmc.devlaunchinjector.Main";
	/** A system property for tests: go the way Windows needs on other systems, too. */
	private static final String REBUILD_PROPERTY = "crtconsole.pcRebuildArguments";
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
		String java = self.command().orElseGet(() -> Path.of(System.getProperty("java.home"), "bin", "java").toString());
		Files.createDirectories(guestFolder);
		// Windows does not tell a program the arguments it was started with.
		String[] arguments = self.arguments().filter(_ -> !Boolean.getBoolean(REBUILD_PROPERTY)).orElse(null);
		if (arguments == null) {
			arguments = rebuildArguments(guestFolder);
		}
		writeSettings(hostFolder.resolve("options.txt"), guestFolder.resolve("options.txt"));

		ProcessBuilder builder = new ProcessBuilder(command(java, arguments, hostFolder, guestFolder, linkFile, world));
		builder.directory(guestFolder.toFile());
		// No icon in the Dock, and the player's window keeps the focus.
		builder.environment().put("SDL_MAC_BACKGROUND_APP", "1");
		// The guest writes its own logs/latest.log.
		builder.redirectErrorStream(true).redirectOutput(guestFolder.resolve("output.log").toFile());
		return builder.start();
	}

	/** Puts together what this Minecraft was started with from what Java and the mod loader know. */
	private static String[] rebuildArguments(Path guestFolder) throws IOException {
		List<String> arguments = new ArrayList<>(ManagementFactory.getRuntimeMXBean().getInputArguments());
		if (System.getProperty("os.name").startsWith("Mac") && !arguments.contains("-XstartOnFirstThread")) {
			arguments.add("-XstartOnFirstThread");
		}
		// The class path can be longer than a command line may be on Windows, so it goes into a file.
		Path classPath = guestFolder.resolve("classpath.txt");
		Files.writeString(classPath, "-classpath\n\"" + System.getProperty("java.class.path").replace("\\", "\\\\") + "\"\n");
		arguments.add("@" + classPath);
		String[] started = System.getProperty("sun.java.command", KNOT).split(" ");
		if (started[0].equals(DEVELOPMENT_MAIN)) {
			arguments.addAll(List.of(started)); // It adds the game's arguments itself.
		} else {
			arguments.add(KNOT);
			arguments.addAll(List.of(FabricLoader.getInstance().getLaunchArguments(false)));
		}
		return arguments.toArray(String[]::new);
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
