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
 */
public class Showcase implements FabricClientGameTest {
	private static final int Y = -60;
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
			minecraft.options.guiScale().set(3);
			minecraft.options.gamma().set(1.0);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set noon", "gamerule advance_time false", "gamerule advance_weather false");
			run(world, "tp @a 0.5 " + Y + " 2.5 0 5");
			context.waitTicks(60);
			room(world);
			context.waitTicks(40);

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
