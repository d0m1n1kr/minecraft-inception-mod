package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.TextInputManager;
import dev.crtconsole.ConsoleType;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.client.ConsoleManager;
import dev.crtconsole.client.screen.PlayScreen;
import dev.crtconsole.client.screen.RomSelectScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;

/**
 * Places televisions in a new world, switches their consoles on with a game each and takes
 * screenshots of every step into the test's screenshots folder.
 *
 * <p>Needs cores and games, which the repository does not hold. Two environment variables name them:
 * CRTCONSOLE_TEST_HOME is a "crtconsole" folder with cores, roms and system, as in a game folder;
 * CRTCONSOLE_TEST_GAMES lists what to play, as "SNES=title;NES=title", with the names of
 * {@link ConsoleType} and titles as the game list shows them. Without them only the blocks are tested.
 */
public class ConsoleClientTest implements FabricClientGameTest {
	private static final BlockPos TV = new BlockPos(0, 101, 2);
	private static final BlockPos TV_FACING_WEST = new BlockPos(2, 100, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("CRTCONSOLE_TEST_PC") != null || System.getenv("CRTCONSOLE_SHOWCASE") != null) {
			return; // Only the PC, see PcClientTest.
		}
		Map<ConsoleType, String> games = provideGames();
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("fill -4 99 -4 12 99 6 minecraft:smooth_stone");
			world.getServer().runCommand("fill -4 100 -4 12 105 6 minecraft:air");
			world.getServer().runCommand("fill -4 100 4 12 104 4 minecraft:spruce_planks");
			world.getServer().runCommand("setblock 0 100 2 minecraft:oak_planks");
			// One television of every kind in a row, to look at.
			int x = 2;
			for (ConsoleType console : ConsoleType.values()) {
				world.getServer().runCommand("setblock " + x++ + " 100 3 " + CrtConsole.televisionId(console) + "[facing=north]");
			}
			// The first version's only television was called crt_tv: worlds from then must keep it, as the Super Nintendo's.
			world.getServer().runCommand("setblock 0 100 0 crtconsole:crt_tv");
			world.getServer().runOnServer(server -> {
				if (server.overworld().getBlockState(new BlockPos(0, 100, 0)).getBlock() != CrtConsole.TELEVISIONS.get(ConsoleType.SNES)) {
					throw new AssertionError("The old block id crt_tv should give the Super Nintendo's television");
				}
			});
			world.getServer().runCommand("setblock 0 100 0 minecraft:air");
			world.getServer().runCommand("tp @a 5.5 100 -0.5 0 20");
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			context.takeScreenshot("all_televisions");

			// The page of the creative inventory with all televisions.
			world.getServer().runCommand("gamemode creative @a");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitForScreen(CreativeModeInventoryScreen.class);
			context.runOnClient(minecraft -> {
				CreativeModeInventoryScreen inventory = (CreativeModeInventoryScreen) minecraft.gui.screen();
				if (!inventory.setSelectedTab(CrtConsole.CONSOLES_TAB)) {
					throw new AssertionError("The creative inventory should have the page of the consoles");
				}
				if (CrtConsole.CONSOLES_TAB.getDisplayItems().size() != ConsoleType.values().length + 5) {
					throw new AssertionError("The page of the consoles should list one television for each console, the block canvas, the PC, the world chest, the rift and its shard");
				}
			});
			context.waitTicks(5);
			context.takeScreenshot("creative_page");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);

			world.getServer().runCommand("tp @a 0.5 100 0.2 0 12");
			boolean first = true;
			for (ConsoleType console : ConsoleType.values()) {
				String id = console.id();
				world.getServer().runCommand("setblock 0 101 2 " + CrtConsole.televisionId(console) + "[facing=north]");
				context.waitTicks(5);
				context.runOnClient(_ -> ConsoleManager.get().use(TV));
				context.waitForScreen(RomSelectScreen.class);
				assertTextInput(context, true, "The game list must ask for typed text, or the search gets no characters from a real keyboard");
				String game = games.get(console);
				if (game == null) {
					context.takeScreenshot(id + "_select");
					context.getInput().pressKey(InputConstants.KEY_ESCAPE);
					context.waitTicks(2);
					continue;
				}

				context.getInput().typeChars(game);
				context.waitTicks(2);
				context.takeScreenshot(id + "_select");
				context.getInput().pressKey(InputConstants.KEY_RETURN);
				context.waitForScreen(PlayScreen.class);
				context.waitTicks(40);
				context.takeScreenshot(id + "_hints");
				// Tap Start a few times to get from the title into the game.
				for (int i = 0; i < 4; i++) {
					context.getInput().holdKeyFor(InputConstants.KEY_RETURN, 4);
					context.waitTicks(50);
				}
				context.runOnClient(_ -> {
					if (ConsoleManager.get().session() == null) {
						throw new AssertionError("The " + console + " should be running");
					}
				});
				context.getInput().pressKey(InputConstants.KEY_TAB);
				context.waitTicks(5);
				context.takeScreenshot(id + "_tab");
				context.getInput().pressKey(InputConstants.KEY_TAB);
				context.waitTicks(5);
				context.takeScreenshot(id + "_tab_again");
				// Far away the console pauses and its sound runs dry; back again the sound must go on.
				world.getServer().runCommand("tp @a 0.5 100 -45");
				context.waitTicks(20);
				assertSoundPlays(context, false, "The " + console + " should be silent while it is paused");
				world.getServer().runCommand("tp @a 0.5 100 0.2 0 12");
				context.waitTicks(30);
				assertSoundPlays(context, true, "The sound of the " + console + " should go on after a pause");
				if (console == ConsoleType.NINTENDO_64) {
					// The stick: in most menus it moves a cursor. Compare with the picture before.
					context.getInput().pressKey(InputConstants.KEY_TAB);
					context.getInput().holdKeyFor(InputConstants.KEY_D, 12);
					context.waitTicks(10);
					context.takeScreenshot(id + "_stick_right");
					context.getInput().pressKey(InputConstants.KEY_TAB);
				}
				if (console == ConsoleType.NINTENDO_DS) {
					// The pen: a click in the lower half of the large picture, which is on for this console.
					context.runOnClient(minecraft -> {
						if (!(minecraft.gui.screen() instanceof PlayScreen)) {
							throw new AssertionError("Expected the play screen");
						}
					});
					int[] size = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getScreenWidth(), minecraft.getWindow().getScreenHeight()});
					context.getInput().setCursorPos(size[0] / 2.0, size[1] * 0.65);
					context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_LEFT, 6);
					context.waitTicks(60);
					context.takeScreenshot(id + "_pen");
				}

				if (first) {
					first = false;
					assertTextInput(context, false, "Playing needs key presses only");
					context.getInput().pressKey(InputConstants.KEY_F5);
					context.waitTicks(10);
					context.getInput().pressKey(InputConstants.KEY_ESCAPE);
					context.waitTicks(5);
					world.getServer().runCommand("tp @a 3.5 100 -2.5 35 5");
					context.waitTicks(20);
					context.runOnClient(_ -> {
						if (!ConsoleManager.get().isRunningAt(TV)) {
							throw new AssertionError("The console should still be on after the player put the joypad down");
						}
					});
					world.getServer().runCommand("setblock 0 101 2 minecraft:air");
					context.waitTicks(10);
					context.runOnClient(_ -> {
						if (ConsoleManager.get().session() != null) {
							throw new AssertionError("The console should be off after its block was removed");
						}
					});

					// A television turned to another side shows its picture on that side, and the saved state comes back.
					world.getServer().runCommand("setblock 2 100 2 " + CrtConsole.televisionId(console) + "[facing=west]");
					world.getServer().runCommand("tp @a 0.3 100 2.5 -90 25");
					context.waitTicks(10);
					context.runOnClient(_ -> ConsoleManager.get().use(TV_FACING_WEST));
					context.waitForScreen(RomSelectScreen.class);
					context.getInput().typeChars(game + " zzzz");
					context.waitTicks(2);
					context.takeScreenshot(id + "_search_no_match");
					for (int i = 0; i < 5; i++) {
						context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
					}
					context.getInput().pressKey(InputConstants.KEY_RETURN);
					context.waitForScreen(PlayScreen.class);
					context.waitTicks(20);
					context.getInput().pressKey(InputConstants.KEY_F8);
					context.waitTicks(20);
					context.takeScreenshot(id + "_facing_west_state_loaded");
					world.getServer().runCommand("setblock 2 100 2 minecraft:air");
					world.getServer().runCommand("tp @a 0.5 100 0.2 0 12");
					context.waitTicks(10);
				} else {
					context.getInput().pressKey(InputConstants.KEY_F10);
					context.waitTicks(5);
					context.runOnClient(_ -> {
						if (ConsoleManager.get().session() != null) {
							throw new AssertionError("F10 should switch the console off");
						}
					});
				}
			}
		}
	}

	/**
	 * Checks whether the window currently delivers typed characters. The test's own typing does not
	 * show this: it hands characters to the screen directly, past the window.
	 */
	private static void assertTextInput(ClientGameTestContext context, boolean expected, String message) {
		boolean enabled = context.computeOnClient(minecraft -> {
			try {
				Field field = TextInputManager.class.getDeclaredField("textInputEnabled");
				field.setAccessible(true);
				return field.getBoolean(minecraft.textInputManager());
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Minecraft's text input manager changed", e);
			}
		});
		if (enabled != expected) {
			throw new AssertionError(message);
		}
	}

	/** Checks whether the running console's sound source plays, by asking the sound system itself. */
	private static void assertSoundPlays(ClientGameTestContext context, boolean expected, String message) {
		boolean plays = context.computeOnClient(_ -> {
			try {
				Field audio = ConsoleManager.class.getDeclaredField("audio");
				audio.setAccessible(true);
				Object output = audio.get(ConsoleManager.get());
				Field source = output.getClass().getDeclaredField("source");
				source.setAccessible(true);
				return AL10.alGetSourcei(source.getInt(output), AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING;
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("The console's sound output changed", e);
			}
		});
		if (plays != expected) {
			throw new AssertionError(message);
		}
	}

	/**
	 * Links the cores, games and BIOS files named by the environment into the test's game folder.
	 * Saves stay in the test's own folder.
	 *
	 * @return the title to play for each console the environment names one for
	 */
	static Map<ConsoleType, String> provideGames() {
		Map<ConsoleType, String> games = new LinkedHashMap<>();
		String home = System.getenv("CRTCONSOLE_TEST_HOME");
		String list = System.getenv("CRTCONSOLE_TEST_GAMES");
		if (home == null || list == null) {
			return games;
		}
		try {
			Path folder = FabricLoader.getInstance().getGameDir().resolve("crtconsole");
			Files.createDirectories(folder);
			for (String part : new String[] {"cores", "roms", "system"}) {
				Path link = folder.resolve(part);
				if (!Files.exists(link)) {
					Files.createSymbolicLink(link, Path.of(home, part));
				}
			}
		} catch (IOException e) {
			throw new AssertionError("Cannot provide the test games", e);
		}
		for (String entry : list.split(";")) {
			if (entry.isBlank()) {
				continue;
			}
			String[] parts = entry.split("=", 2);
			games.put(ConsoleType.valueOf(parts[0].trim()), parts[1].trim());
		}
		return games;
	}
}
