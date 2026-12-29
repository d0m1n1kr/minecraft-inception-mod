package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.client.ConsoleManager;
import dev.crtconsole.client.screen.PlayScreen;
import dev.crtconsole.client.screen.RomSelectScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;

/**
 * Plays Game Boy games on the huge wall of blocks. CRTCONSOLE_TEST_CANVAS lists their titles,
 * separated by ";"; cores and games come from where {@link ConsoleClientTest} takes them.
 */
public class CanvasClientTest implements FabricClientGameTest {
	private static final BlockPos CONSOLE = new BlockPos(0, 100, 2);
	// The wall for a console that looks north: 112 blocks to the south, its lowest row 8 blocks up.
	private static final int WALL_Z = 2 + 112, WALL_BOTTOM = 108;

	@Override
	public void runTest(ClientGameTestContext context) {
		String titles = System.getenv("CRTCONSOLE_TEST_CANVAS");
		if (titles == null) {
			return;
		}
		ConsoleClientTest.provideGames();
		context.runOnClient(minecraft -> {
			minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
			minecraft.options.renderDistance().set(16);
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("fill -4 99 -4 4 99 6 minecraft:smooth_stone");
			world.getServer().runCommand("setblock 0 100 2 crtconsole:block_canvas[facing=north]");
			world.getServer().runCommand("tp @a 0.5 100 -0.5 0 20");
			context.waitFor(minecraft -> minecraft.level.hasChunk(-6, WALL_Z >> 4) && minecraft.level.hasChunk(5, WALL_Z >> 4));
			context.waitTicks(100);
			// In the way of the wall: must survive it.
			world.getServer().runCommand("setblock 0 150 " + WALL_Z + " minecraft:gold_block");
			context.waitTicks(5);
			assertGold(context, "The test needs a block in the way of the wall");
			context.takeScreenshot("canvas_off");

			for (String title : titles.split(";")) {
				String name = "canvas_" + title.toLowerCase().replaceAll("[^a-z0-9]+", "_");
				context.runOnClient(_ -> ConsoleManager.get().use(CONSOLE));
				context.waitForScreen(RomSelectScreen.class);
				context.getInput().typeChars(title);
				context.waitTicks(2);
				context.getInput().pressKey(InputConstants.KEY_RETURN);
				context.waitForScreen(PlayScreen.class);
				context.waitTicks(200);
				for (int i = 0; i < 5; i++) {
					context.getInput().holdKeyFor(InputConstants.KEY_RETURN, 4);
					context.waitTicks(40);
				}
				context.takeScreenshot(name + "_start");
				// Run to the right: a scrolling game changes most of its picture.
				context.getInput().holdKeyFor(InputConstants.KEY_D, 60);
				context.takeScreenshot(name + "_playing");
				int pixels = countPixels(context);
				if (pixels < 500) {
					throw new AssertionError("The wall should show a picture, but has only " + pixels + " blocks");
				}
				// Put the joypad down: a click past the picture does nothing, a click on it goes on playing.
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitTicks(5);
				for (int button : new int[] {InputConstants.MOUSE_BUTTON_RIGHT, InputConstants.MOUSE_BUTTON_LEFT}) {
					world.getServer().runCommand("tp @a 0.5 100 -0.5 180 -30");
					context.waitTicks(5);
					context.getInput().pressMouse(button);
					context.waitTicks(5);
					context.runOnClient(minecraft -> {
						if (minecraft.gui.screen() != null) {
							throw new AssertionError("A click past the picture should do nothing");
						}
					});
					world.getServer().runCommand("tp @a 0.5 100 -0.5 10 -20");
					context.waitTicks(5);
					context.getInput().pressMouse(button);
					context.waitForScreen(PlayScreen.class);
					context.getInput().pressKey(InputConstants.KEY_ESCAPE);
					context.waitTicks(5);
				}
				// Close to the wall, to look at its blocks.
				world.getServer().runCommand("gamemode spectator @a");
				world.getServer().runCommand("tp @a 50 135 88 -35 0");
				context.waitTicks(30);
				context.takeScreenshot(name + "_close");
				world.getServer().runCommand("tp @a 0.5 100 -0.5 0 -30");
				world.getServer().runCommand("gamemode survival @a");
				context.waitTicks(10);
				context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				context.waitForScreen(PlayScreen.class);
				context.getInput().pressKey(InputConstants.KEY_F10);
				context.waitTicks(5);
				if (countPixels(context) != 0) {
					throw new AssertionError("The wall should be gone after the console was switched off");
				}
				assertGold(context, "The wall must not replace blocks of the world");
				if (context.<Boolean, RuntimeException>computeOnClient(minecraft -> minecraft.gui.hud.isHidden())) {
					throw new AssertionError("Hand and hotbar should be back after playing");
				}
			}
		}
	}

	private static void assertGold(ClientGameTestContext context, String message) {
		context.runOnClient(minecraft -> {
			if (!minecraft.level.getBlockState(new BlockPos(0, 150, WALL_Z)).is(Blocks.GOLD_BLOCK)) {
				throw new AssertionError(message);
			}
		});
	}

	private static int countPixels(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> {
			int count = 0;
			for (int x = -90; x <= 90; x++) {
				for (int z = WALL_Z - 2; z <= WALL_Z; z++) {
					for (int y = WALL_BOTTOM; y < WALL_BOTTOM + 144; y++) {
					if (minecraft.level.getBlockState(new BlockPos(x, y, z)).is(CrtConsole.CANVAS_PIXEL)) {
						count++;
					}
				}
				}
			}
			return count;
		});
	}
}
