package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.ConsoleType;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.client.ConsoleManager;
import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.client.screen.PlayScreen;
import dev.crtconsole.client.screen.RomSelectScreen;
import dev.crtconsole.rift.RiftTravel;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

/**
 * Not a test: builds a scene and takes the pictures for the project page. Runs alone if
 * CRTCONSOLE_SHOWCASE is set, with CRTCONSOLE_TEST_HOME naming a folder with the Game Boy core and
 * the program of tools/make_demo_rom.py as roms/gb/Demo.gb. The pictures go to the folder CRTCONSOLE_SHOWCASE names.
 * With CRTCONSOLE_FILM set as well it records scenes instead, as single pictures for tools/make_films.sh.
 */
public class Showcase implements FabricClientGameTest {
	private static final boolean FILM = System.getenv("CRTCONSOLE_FILM") != null;
	/** The floor. For the films it is as high as the land usually is in the second game, as rifts keep the height. */
	private static final int Y = FILM ? 100 : -60;
	private static int frame;
	private static final BlockPos TV = new BlockPos(-2, Y + 1, 8), PC = new BlockPos(5, Y + 1, 8), CANVAS = new BlockPos(0, Y, -30);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("CRTCONSOLE_SHOWCASE") == null) {
			return;
		}
		ConsoleClientTest.provideGames();
		context.runOnClient(minecraft -> {
			minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
			minecraft.options.renderDistance().set(16);
			minecraft.options.guiScale().set(FILM ? 2 : 3);
			minecraft.options.gamma().set(1.0);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set noon", "gamerule advance_time false", "gamerule advance_weather false");
			run(world, "tp @a 0.5 " + Y + " 2.5 0 5");
			context.waitTicks(FILM ? 5 : 60);
			if (FILM) {
				run(world, "gamerule send_command_feedback false", "fill -30 " + (Y - 2) + " -30 30 " + (Y - 1) + " 30 grass_block");
			}
			room(world);
			context.waitTicks(40);
			if (FILM) {
				films(context, world);
				return;
			}

			play(context, TV);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.runOnClient(_ -> PcManager.get().use(PC));
			context.waitFor(_ -> PcManager.get().screenTexture(PC) != null, 3600);
			context.waitTicks(200);
			context.getInput().pressKey(InputConstants.KEY_F12);
			world.getServer().runOnServer(server -> {
				RiftTravel.prepare(server.overworld(), new BlockPos(8, Y, 6), false);
			});
			hideHud(context, true);
			shot(context, world, "room", "0.5 " + (Y + 0.3) + " 1.2 0 6");
			shot(context, world, "televisions", "-2.2 " + (Y + 0.1) + " 5.6 -4 14");
			shot(context, world, "pc", "5.9 " + Y + " 5.7 14 18");

			world.getServer().runOnServer(server -> {
				RiftTravel.prepare(server.overworld(), new BlockPos(-3, Y, -14), false);
				RiftTravel.prepare(server.overworld(), new BlockPos(3, Y, -14), true);
			});
			run(world, "time set 12800");
			context.waitTicks(60);
			shot(context, world, "rifts", "0.5 " + (Y - 0.2) + " -10.2 180 2");
			run(world, "fill -3 " + Y + " -14 3 " + (Y + 1) + " -14 air");

			run(world, "setblock 0 " + Y + " -30 crtconsole:block_canvas[facing=south]", "time set 12200");
			run(world, "tp @a 0.5 " + Y + " -27.5 180 -30");
			context.waitTicks(100);
			hideHud(context, false);
			play(context, CANVAS);
			context.waitTicks(260); // Until the hints are gone.
			picture(context, "canvas");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			hideHud(context, true);
			shot(context, world, "canvas_close", "34 " + (Y + 24) + " -112 160 -28");
		}
	}

	private static void films(ClientGameTestContext context, TestSingleplayerContext world) {
		context.getInput().resizeWindow(960, 540);
		// 1: a console.
		run(world, "tp @a -1.4 " + Y + " 6.6 0 -1");
		context.waitTicks(220); // Until the messages are gone.
		film(context, "console", 10);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		film(context, "console", 12);
		for (String letter : "demo".split("")) {
			context.getInput().typeChars(letter);
			film(context, "console", 4);
		}
		film(context, "console", 6);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		film(context, "console", 80);
		context.getInput().pressKey(InputConstants.KEY_F10);
		context.waitTicks(10);

		// 2: the PC.
		run(world, "clear @a", "tp @a 5.7 " + Y + " 6.75 0 8");
		context.waitTicks(20);
		film(context, "pc", 8);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		film(context, "pc", 24);
		context.waitFor(_ -> PcManager.get().screenTexture(PC) != null, 3600);
		context.waitTicks(100); // Past the loading screen.
		film(context, "pc", 24);
		context.getInput().pressKey(InputConstants.KEY_F10);
		film(context, "pc", 16);
		click(context, 0.5, 0.443); // Singleplayer
		context.waitTicks(20);
		film(context, "pc", 12);
		click(context, 0.5, 0.319); // Game mode, twice: creative
		click(context, 0.5, 0.319);
		film(context, "pc", 8);
		click(context, 0.31, 0.945); // Create New World
		context.waitFor(_ -> PcManager.get().wantsMouseGrabbed(), 3600);
		context.waitTicks(80);

		// An island in the second game, at the place of the room.
		inside(context, "gamerule send_command_feedback false", "time set noon", "gamerule advance_time false", "gamerule advance_weather false",
			"tp @s 8 " + (Y + 20) + " 5");
		context.waitTicks(60);
		inside(context, "tp @s 8 " + (Y + 20) + " 5", "fill -14 " + Y + " -12 30 " + (Y + 14) + " 26 air", "fill -14 " + (Y - 3) + " -12 30 " + (Y - 1) + " 26 grass_block",
			"place feature minecraft:cherry 3 " + Y + " 15", "place feature minecraft:cherry 15 " + Y + " 13", "place feature minecraft:cherry 0 " + Y + " -6",
			"place feature minecraft:cherry 15 " + Y + " -5", "fill 5 " + Y + " 12 6 " + Y + " 13 pink_tulip", "fill 11 " + Y + " 9 12 " + Y + " 9 azure_bluet",
			"setblock 4 " + Y + " 2 allium", "setblock 12 " + Y + " 1 cornflower",
			"setblock 2 " + Y + " 6 crtconsole:world_chest[facing=north]", "tp @s 2.5 " + Y + " 4.2 0 38");
		inside(context, "tp @s 8.5 " + Y + " -9 -20 0");
		context.waitTicks(100);
		context.getInput().holdKey(InputConstants.KEY_W);
		for (int i = 0; i < 30; i++) {
			context.getInput().moveCursor(9, 0);
			film(context, "pc", 2);
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		film(context, "pc", 6);
		inside(context, "tp @s 2.5 " + Y + " 4.2 0 38");
		context.waitTicks(40);
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitTicks(5);

		// 3: the world chest.
		WorldChestTest.clear();
		run(world, "setblock 2 " + Y + " 6 crtconsole:world_chest[facing=north]", "give @a diamond 16", "give @a golden_apple 5",
			"give @a diamond_sword[enchantments={\"minecraft:sharpness\":5}]", "tp @a 2.5 " + Y + " 4.2 0 38");
		context.waitTicks(150); // Until the messages about recipes are gone.
		film(context, "chest", 10);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		film(context, "chest", 12);
		for (int slot = 54; slot < 57; slot++) {
			int from = slot;
			world.getServer().runOnServer(server -> {
				var player = server.getPlayerList().getPlayers().getFirst();
				player.containerMenu.quickMoveStack(player, from);
			});
			film(context, "chest", 8);
		}
		film(context, "chest", 6);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		film(context, "chest", 6);
		run(world, "tp @a 5.7 " + Y + " 6.75 0 8");
		context.waitTicks(10);
		context.runOnClient(_ -> PcManager.get().use(PC));
		context.waitTicks(20);
		film(context, "chest", 10);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		film(context, "chest", 20);
		for (int i = 0; i < 3; i++) {
			click(context, 0.32 + 0.045 * i, 0.307); // From the chest into the inventory.
			film(context, "chest", 4);
			click(context, 0.32 + 0.045 * i, 0.533);
			film(context, "chest", 4);
		}
		film(context, "chest", 12);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(5);
		inside(context, "clear @s", "tp @s 4.5 " + Y + " 20 0 0");
		context.getInput().pressKey(InputConstants.KEY_F12);

		// 4: through a rift and back.
		run(world, "fill 4 " + Y + " 6 10 " + (Y + 1) + " 6 air", "setblock 8 " + Y + " 5 crtconsole:rift", "setblock 8 " + (Y + 1) + " 5 crtconsole:rift[half=upper]",
			"fill 2 " + Y + " 6 3 " + (Y + 1) + " 8 air", "clear @a", "give @a diamond_sword", "tp @a 8.5 " + Y + " 0.6 0 6");
		context.waitTicks(150);
		film(context, "rift", 14);
		context.getInput().holdKey(InputConstants.KEY_W);
		for (int i = 0; i < 60 && !context.<Boolean, RuntimeException>computeOnClient(_ -> PcManager.get().isTravelling()); i++) {
			film(context, "rift", 2);
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		film(context, "rift", 24);
		context.getInput().holdKey(InputConstants.KEY_W);
		film(context, "rift", 20);
		context.getInput().releaseKey(InputConstants.KEY_W);
		for (int i = 0; i < 25; i++) {
			context.getInput().moveCursor(50, 0);
			film(context, "rift", 1);
		}
		film(context, "rift", 16);
		context.getInput().holdKey(InputConstants.KEY_W);
		for (int i = 0; i < 60 && context.<Boolean, RuntimeException>computeOnClient(_ -> PcManager.get().isTravelling()); i++) {
			film(context, "rift", 2);
		}
		context.getInput().releaseKey(InputConstants.KEY_W);
		film(context, "rift", 10);
		for (int i = 0; i < 20; i++) {
			context.getInput().moveCursor(-45, 0);
			film(context, "rift", 1);
		}
		film(context, "rift", 24);
	}

	/** Records for some ticks, a picture for every second one. */
	private static void film(ClientGameTestContext context, String name, int ticks) {
		for (int i = 0; i < ticks; i++) {
			if (frame++ % 2 == 0) {
				context.takeScreenshot(TestScreenshotOptions.of(name + "_%05d".formatted(frame)).disableCounterPrefix()
					.withDestinationDir(Path.of(System.getenv("CRTCONSOLE_SHOWCASE"), "film")));
			}
			context.waitTick();
		}
	}

	/** Commands for the second game, whose picture fills the window. */
	private static void inside(ClientGameTestContext context, String... commands) {
		for (String command : commands) {
			PcClientTest.command(context, command);
		}
	}

	/** Clicks on a place of the second game's picture, which fills the window's height. */
	private static void click(ClientGameTestContext context, double x, double y) {
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getScreenWidth(), minecraft.getWindow().getScreenHeight()});
		context.getInput().setCursorPos(window[0] / 2.0 + (x - 0.5) * window[1] * 4 / 3, y * window[1]);
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void room(TestSingleplayerContext world) {
		int top = Y + 5;
		run(world, "fill -9 " + (Y - 1) + " -1 11 " + top + " 10 stripped_dark_oak_wood",
			"fill -8 " + Y + " 0 10 " + (top - 1) + " 9 air",
			"fill -8 " + (Y - 1) + " 0 10 " + (Y - 1) + " 9 spruce_planks",
			"fill -9 " + Y + " 10 11 " + top + " 10 deepslate_tiles",
			"fill -6 " + (Y + 1) + " -1 8 " + (Y + 3) + " -1 air",
			"fill -6 " + (Y - 1) + " 2 6 " + (Y - 1) + " 6 spruce_planks",
			"fill -5 " + Y + " 2 4 " + Y + " 5 purple_carpet", "fill -4 " + Y + " 3 3 " + Y + " 4 magenta_carpet",
			"fill -7 " + Y + " 8 1 " + Y + " 9 barrel[facing=up]",
			"fill -7 " + (Y + 1) + " 9 1 " + (Y + 3) + " 9 bookshelf", "fill -6 " + (Y + 2) + " 9 0 " + (Y + 2) + " 9 chiseled_bookshelf[facing=north]",
			"fill 4 " + Y + " 8 6 " + Y + " 8 dark_oak_planks",
			"setblock -8 " + (Y + 3) + " 5 lantern[hanging=true]", "setblock 3 " + (top - 1) + " 4 lantern[hanging=true]", "setblock -5 " + (top - 1) + " 4 lantern[hanging=true]",
			"setblock 9 " + (top - 1) + " 4 lantern[hanging=true]", "setblock 3 " + Y + " 9 potted_azalea_bush", "setblock 7 " + Y + " 9 crtconsole:world_chest[facing=north]",
			"setblock 4 " + (Y + 1) + " 8 potted_red_tulip", "fill 4 " + (Y + 3) + " 9 6 " + (Y + 3) + " 9 dark_oak_slab[type=top]", "setblock 5 " + (Y + 4) + " 9 soul_lantern");
		for (int x = -7; x <= 9; x += 2) {
			run(world, "setblock " + x + " " + (top - 1) + " 7 lantern[hanging=true]", "setblock " + x + " " + top + " 5 ochre_froglight", "setblock " + x + " " + top + " 2 ochre_froglight");
		}
		int x = -6;
		for (ConsoleType console : ConsoleType.values()) {
			// The Game Boy, which is on, stands at -2.
			int at = console == ConsoleType.GAME_BOY ? TV.getX() : x == TV.getX() ? ++x : x;
			if (console != ConsoleType.GAME_BOY) {
				x++;
			}
			run(world, "setblock " + at + " " + (Y + 1) + " 8 " + CrtConsole.televisionId(console) + "[facing=north]");
		}
		run(world, "setblock 5 " + (Y + 1) + " 8 crtconsole:pc[facing=north]");
	}

	private static void play(ClientGameTestContext context, BlockPos console) {
		context.runOnClient(_ -> ConsoleManager.get().use(console));
		context.waitForScreen(RomSelectScreen.class);
		context.getInput().typeChars("Demo");
		context.waitTicks(2);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitForScreen(PlayScreen.class);
		context.waitTicks(40);
	}

	private static void hideHud(ClientGameTestContext context, boolean hide) {
		context.runOnClient(minecraft -> {
			if (minecraft.gui.hud.isHidden() != hide) {
				minecraft.gui.hud.toggle();
			}
		});
	}

	private static void shot(ClientGameTestContext context, TestSingleplayerContext world, String name, String place) {
		// Flying, so that the eye can be anywhere.
		world.getServer().runOnServer(server -> {
			var player = server.getPlayerList().getPlayers().getFirst();
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
		});
		run(world, "tp @a " + place);
		context.waitTicks(50);
		picture(context, name);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(1920, 1080)
			.withDestinationDir(Path.of(System.getenv("CRTCONSOLE_SHOWCASE"))));
	}

	private static void run(TestSingleplayerContext world, String... commands) {
		for (String command : commands) {
			world.getServer().runCommand(command);
		}
	}
}
