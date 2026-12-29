package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.chest.WorldChest;
import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.client.pc.PcScreen;
import java.lang.reflect.Field;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.openal.AL10;

/**
 * Switches a PC on, creates a world in the second Minecraft with the mouse, walks and looks around
 * in it. Runs only, and then alone, if CRTCONSOLE_TEST_PC is set: it starts a whole second game.
 */
public class PcClientTest implements FabricClientGameTest {
	private static final BlockPos PC = new BlockPos(0, 101, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("CRTCONSOLE_TEST_PC") == null) {
			return;
		}
		if (System.getenv("CRTCONSOLE_TEST_PC").equals("windows")) {
			System.setProperty("crtconsole.pcRebuildArguments", "true");
		}
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
		TestWorldSave left = play(context);
		if (left != null) {
			RiftTest.goOn(context, left);
		}
	}

	/** Returns the world if the player closed it while in the second game. */
	private static TestWorldSave play(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("fill -26 99 -26 26 99 26 minecraft:smooth_stone");
			world.getServer().runCommand("setblock 0 100 2 minecraft:oak_planks");
			world.getServer().runCommand("setblock 0 101 2 crtconsole:pc[facing=north]");
			world.getServer().runCommand("tp @a 0.7 100 1.3 8 10");
			world.getConnection().waitForChunksRender();
			context.waitTicks(10);
			context.takeScreenshot("pc_off");

			context.runOnClient(minecraft -> {
				// The second game copies the volume as it starts: it plays aloud, this one stays silent.
				var volume = minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER);
				volume.set(1.0);
				PcManager.get().use(PC);
				volume.set(0.0);
			});
			float[] view = view(context);
			context.waitForScreen(PcScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("pc_starting");
			context.waitFor(_ -> PcManager.get().screenTexture(PC) != null, 3600);
			context.waitTicks(200);
			context.takeScreenshot("pc_title");
			if (!Arrays.equals(view, view(context))) {
				throw new AssertionError("Sitting down at the PC must not change what the player looks at");
			}

			// On the monitor in the world, where the PC starts: the pointer must meet the buttons there.
			click(context, 0.5, 0.443); // Singleplayer
			context.waitTicks(40);
			context.takeScreenshot("pc_new_world");
			click(context, 0.5, 0.319); // Game mode: hardcore, then creative, which allows commands
			click(context, 0.5, 0.319);
			click(context, 0.31, 0.945); // Create New World
			// The second game grabs the mouse as soon as its world is there.
			context.waitFor(_ -> PcManager.get().wantsMouseGrabbed(), 1200);
			context.waitTicks(60);
			context.takeScreenshot("pc_in_world");
			command(context, "fill ~-2 200 ~-2 ~2 200 ~4 minecraft:smooth_stone");
			command(context, "setblock ~ 201 ~2 crtconsole:pc[facing=north]");
			command(context, "tp @s ~ 201 ~ 0 35");
			context.waitTicks(40);
			context.takeScreenshot("pc_pc_in_pc");

			if (System.getenv("CRTCONSOLE_TEST_PC").equals("rift")) {
				RiftTest.run(context, world, PC);
				return null;
			}
			if (System.getenv("CRTCONSOLE_TEST_PC").equals("resume")) {
				RiftTest.goAndStay(context, world, PC);
				RiftTest.quitOverThere(context);
				return world.getWorldSave();
			}
			int[] before = picture(context);
			turn(context, 30);
			assertChanged(before, picture(context), 0.3, "Moving the mouse should turn the view in the second game");
			context.takeScreenshot("pc_turned");
			turn(context, -30);
			command(context, "tp @s ~ ~ ~ 0 35");

			assertSoundAtPc(context);
			takeFromWorldChest(context, world);
			long start = System.nanoTime();
			int first = context.computeOnClient(_ -> PcManager.get().picturesShown());
			context.waitTicks(100);
			double seconds = (System.nanoTime() - start) / 1e9;
			CrtConsole.LOGGER.info("PC pictures per second: {}, own frames per second: {}",
				Math.round((context.<Integer, RuntimeException>computeOnClient(_ -> PcManager.get().picturesShown()) - first) / seconds),
				context.<Integer, RuntimeException>computeOnClient(minecraft -> minecraft.getFps()));

			if (System.getenv("CRTCONSOLE_TEST_PC").equals("nested")) {
				pcInsidePc(context);
			}
			context.getInput().pressKey(InputConstants.KEY_F10);
			context.waitTicks(5);
			context.takeScreenshot("pc_large_again");
			context.getInput().pressKey(InputConstants.KEY_F12);
			context.waitFor(minecraft -> minecraft.gui.screen() == null);
			if (context.<Boolean, RuntimeException>computeOnClient(minecraft -> minecraft.gui.hud.isHidden())) {
				throw new AssertionError("Hand and hotbar should be back");
			}
			context.waitTicks(20);
			context.takeScreenshot("pc_from_outside");
			context.runOnClient(_ -> {
				if (!PcManager.get().isOn()) {
					throw new AssertionError("The PC should stay on when the player gets up");
				}
			});
			world.getServer().runCommand("setblock 0 101 2 minecraft:air");
			context.waitFor(_ -> !PcManager.get().isOn());
			return null;
		}
	}

	private static void pcInsidePc(ClientGameTestContext context) {
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(600);
		context.takeScreenshot("pc_third_title");
		context.getInput().holdKey(InputConstants.KEY_LSHIFT);
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
		context.waitTicks(30);
		context.takeScreenshot("pc_third_from_second");
	}

	static void command(ClientGameTestContext context, String command) {
		context.getInput().pressKey(InputConstants.KEY_T);
		context.waitTicks(4);
		context.getInput().typeChars("/" + command);
		context.waitTicks(4);
		context.getInput().pressKey(InputConstants.KEY_RETURN);
		context.waitTicks(6);
	}

	/** Several movements: the game ignores the first after it grabbed the mouse. */
	private static void turn(ClientGameTestContext context, int step) {
		for (int i = 0; i < 11; i++) {
			context.getInput().moveCursor(i == 0 ? 1 : step, 0);
			context.waitTick();
		}
		context.waitTicks(10);
	}

	/** Asks the sound system itself: the second game's sound must be audible, playing and at the PC. */
	private static void assertSoundAtPc(ClientGameTestContext context) {
		context.runOnClient(_ -> {
			try {
				Object output = field(field(PcManager.get(), "speaker"), "output");
				int source = (int) field(output, "source");
				float[] x = new float[1], y = new float[1], z = new float[1];
				AL10.alGetSource3f(source, AL10.AL_POSITION, x, y, z);
				boolean plays = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING;
				CrtConsole.LOGGER.info("PC sound: loudest {}, plays {}, at {} {} {}", PcManager.get().loudestSound(), plays, x[0], y[0], z[0]);
				if (PcManager.get().loudestSound() < 100 || !plays || !BlockPos.containing(x[0], y[0], z[0]).equals(PC)) {
					throw new AssertionError("The second game should be heard at the PC");
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("The PC's sound output changed", e);
			}
		});
	}

	private static Object field(Object owner, String name) throws ReflectiveOperationException {
		Field field = owner.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return field.get(owner);
	}

	private static int[] picture(ClientGameTestContext context) {
		return context.computeOnClient(_ -> PcManager.get().picture().clone());
	}

	private static void assertChanged(int[] before, int[] after, double atLeast, String message) {
		int changed = 0;
		for (int i = 0; i < before.length; i++) {
			if (before[i] != after[i]) {
				changed++;
			}
		}
		if (changed < atLeast * before.length) {
			throw new AssertionError(message + " (" + 100 * changed / before.length + "% of the picture changed)");
		}
	}

	/** Diamonds put into the world chest in this game are taken out in the second one. */
	private static void takeFromWorldChest(ClientGameTestContext context, TestSingleplayerContext world) {
		WorldChestTest.clear();
		BlockPos chest = new BlockPos(1, 100, 1);
		world.getServer().runCommand("setblock 1 100 1 crtconsole:world_chest");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			WorldChest.open(player, chest);
			player.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND, 7));
			player.closeContainer();
		});
		// Opening it closed the PC's screen in this game: sit down again.
		context.waitTicks(5);
		context.runOnClient(_ -> PcManager.get().use(PC));
		context.waitTicks(5);
		command(context, "setblock ~ 201 ~2 crtconsole:world_chest[facing=north]");
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(20);
		context.takeScreenshot("pc_world_chest");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			WorldChest.open(player, chest);
			if (player.containerMenu != player.inventoryMenu) {
				throw new AssertionError("The chest must not open here while the second game has it open");
			}
		});
		click(context, 0.32, 0.307); // First slot of the chest, then first slot of the inventory
		click(context, 0.32, 0.533);
		context.waitTicks(5);
		context.takeScreenshot("pc_world_chest_taken");
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(20);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			WorldChest.open(player, chest);
			if (player.containerMenu == player.inventoryMenu || !player.containerMenu.getSlot(0).getItem().isEmpty()) {
				throw new AssertionError("The second game took the diamonds: the chest should open here again, and be empty");
			}
			player.closeContainer();
		});
		context.waitTicks(5);
		context.runOnClient(_ -> PcManager.get().use(PC));
		command(context, "setblock ~ 201 ~2 crtconsole:pc[facing=north]");
	}

	/** Where the player looks to and the field of view. */
	private static float[] view(ClientGameTestContext context) {
		return context.computeOnClient(minecraft -> new float[] {
			minecraft.player.getYRot(), minecraft.player.getXRot(), minecraft.gameRenderer.mainCamera().getFov()});
	}

	/** Clicks on a place of the picture on the monitor, which stands a little askew before the player. */
	private static void click(ClientGameTestContext context, double x, double y) {
		double[] place = context.computeOnClient(minecraft -> {
			Camera camera = minecraft.gameRenderer.mainCamera();
			// The glass in the model of the PC, which looks north: east is on the left.
			Vec3 point = new Vec3(PC.getX() + (15 - 10 * x) / 16, PC.getY() + (11 - 7.5 * y) / 16, PC.getZ() + 5 / 16.0).subtract(camera.position());
			double depth = point.dot(new Vec3(camera.forwardVector())) * Math.tan(Math.toRadians(camera.getFov()) / 2);
			double width = minecraft.getWindow().getScreenWidth(), height = minecraft.getWindow().getScreenHeight();
			return new double[] {width / 2 - point.dot(new Vec3(camera.leftVector())) / depth * height / 2,
				height / 2 - point.dot(new Vec3(camera.upVector())) / depth * height / 2};
		});
		context.getInput().setCursorPos(place[0], place[1]);
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}
}
