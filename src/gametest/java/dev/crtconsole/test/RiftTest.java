package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.rift.RiftSpawner;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import dev.crtconsole.rift.RiftTravel;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/** Goes through the rift beside the PC into the second Minecraft and back, with worn and held things. Part of {@link PcClientTest}. */
final class RiftTest {
	/** Where the button to quit is in the menu, from the top. */
	private static final double QUIT_BUTTON = 0.63;

	private RiftTest() {
	}

	/** The second game has a world open in creative mode; the player sits at the PC. */
	static void run(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pc) {
		PcClientTest.command(context, "give @s minecraft:dirt 5"); // The figure's own, to be put aside.
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		context.waitTicks(20);
		int pictures = context.computeOnClient(_ -> PcManager.get().picturesShown());
		context.waitTicks(60);
		pictures = context.<Integer, RuntimeException>computeOnClient(_ -> PcManager.get().picturesShown()) - pictures;
		CrtConsole.LOGGER.info("MEASURE pictures of the unattended game in three seconds: {}", pictures);
		if (pictures > 30) {
			throw new AssertionError("The second game should stand still while nobody is at the PC");
		}
		context.takeScreenshot("rift_nobody_at_pc");
		BlockPos rift = world.getServer().computeOnServer(server -> {
			for (BlockPos pos : BlockPos.betweenClosed(pc.offset(-4, -4, -4), pc.offset(4, 4, 4))) {
				if (server.overworld().getBlockState(pos).is(CrtConsole.RIFT)) {
					return pos.immutable();
				}
			}
			throw new AssertionError("A rift should have opened beside the PC");
		});
		world.getServer().runCommand("item replace entity @a armor.head with minecraft:golden_helmet");
		world.getServer().runCommand("item replace entity @a weapon.offhand with minecraft:shield");
		world.getServer().runCommand("item replace entity @a hotbar.3 with minecraft:diamond_sword[custom_name=\"Wanderer\"]");
		context.waitTicks(10);
		context.takeScreenshot("rift_beside_pc");
		String into = (rift.getX() + 0.5) + " " + rift.getY() + " " + (rift.getZ() + 0.5);
		world.getServer().runCommand("tp @a " + into + " 0 10");
		context.waitFor(_ -> PcManager.get().isTravelling(), 200);
		context.waitTicks(60);
		context.takeScreenshot("rift_other_side");
		world.getServer().runOnServer(server -> {
			if (!server.getPlayerList().getPlayers().getFirst().getInventory().isEmpty()) {
				throw new AssertionError("The body left behind should have nothing left");
			}
		});
		long time = gameTime(world);
		context.waitTicks(20);
		if (gameTime(world) != time) {
			throw new AssertionError("The world left behind should stand still");
		}
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitTicks(5);
		if (!context.<Boolean, RuntimeException>computeOnClient(_ -> PcManager.get().isTravelling())) {
			throw new AssertionError("Only a rift leads back");
		}

		PcClientTest.command(context, "give @s minecraft:emerald 3");
		PcClientTest.command(context, "tp @s ~ ~ ~3");
		context.waitTicks(30);
		context.takeScreenshot("rift_seen_from_there");
		PcClientTest.command(context, "tp @s " + into);
		context.waitFor(_ -> !PcManager.get().isTravelling(), 200);
		context.waitTicks(20);
		context.takeScreenshot("rift_back_again");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (!player.getInventory().getItem(3).getHoverName().getString().equals("Wanderer")
					|| !player.getItemBySlot(EquipmentSlot.HEAD).is(Items.GOLDEN_HELMET) || !player.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD)
					|| player.getInventory().countItem(Items.EMERALD) != 3 || player.getInventory().countItem(Items.DIRT) != 0) {
				throw new AssertionError("Everything carried should have come back, and only that");
			}
			if (!player.blockPosition().equals(rift)) {
				throw new AssertionError("Back at " + player.blockPosition() + " instead of " + rift);
			}
			if (RiftSpawner.openNear(player, false) == null) {
				throw new AssertionError("A rift should find a place near the player");
			}
		});
		context.runOnClient(_ -> PcManager.get().use(pc));
		context.waitTicks(20);
		context.takeScreenshot("rift_figure_back_in_its_place");

		// Sitting at the PC, walk the figure itself out: the outer body comes to the rift and keeps its things.
		PcClientTest.command(context, "tp @s 8.5 250 8.5"); // Commands work only near the player.
		context.waitTicks(40);
		PcClientTest.command(context, "fill 6 200 6 10 200 10 minecraft:stone");
		PcClientTest.command(context, "setblock 8 201 8 crtconsole:rift[outward=true]");
		PcClientTest.command(context, "setblock 8 202 8 crtconsole:rift[outward=true,half=upper]");
		PcClientTest.command(context, "tp @s 8.5 201 8.5");
		context.waitFor(minecraft -> minecraft.gui.screen() == null, 200);
		context.waitTicks(20);
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (player.getInventory().countItem(Items.EMERALD) != 3 || player.getInventory().countItem(Items.DIRT) != 5 || !player.blockPosition().equals(new BlockPos(8, 201, 8))) {
				throw new AssertionError("Own things and those from inside should be together, at the same place as inside");
			}
		});
		context.runOnClient(_ -> PcManager.get().use(pc));
		context.waitTicks(20);

		// Die over there: wake up at home without the things, which lie where it happened.
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		world.getServer().runCommand("tp @a " + (rift.getX() + 0.5) + " 100 " + (rift.getZ() - 4.5) + " 0 10");
		context.waitTicks(20);
		world.getServer().runCommand("tp @a " + into + " 0 10");
		context.waitFor(_ -> PcManager.get().isTravelling(), 200);
		context.waitTicks(40);
		PcClientTest.command(context, "tp @s ~ ~ ~3");
		PcClientTest.command(context, "kill @s");
		context.waitTicks(10);
		context.takeScreenshot("rift_death");
		context.waitFor(_ -> !PcManager.get().isTravelling(), 400);
		context.waitTicks(20);
		context.takeScreenshot("rift_woke_up");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			if (!player.isAlive() || !player.getInventory().isEmpty() || !player.blockPosition().equals(rift)) {
				throw new AssertionError("The traveller should wake up at the rift, without the things, not at " + player.blockPosition()
					+ ", alive " + player.isAlive() + ", with " + player.getInventory().getNonEquipmentItems());
			}
		});
		context.runOnClient(_ -> PcManager.get().use(pc));
		context.waitTicks(20);
		context.takeScreenshot("rift_figure_alive_in_its_place");
		PcClientTest.command(context, "tp @s " + (rift.getX() + 0.5) + " " + rift.getY() + " " + (rift.getZ() + 3.5));
		context.waitTicks(60);
		context.takeScreenshot("rift_things_found");
	}

	/** Goes into the second game and picks something up there; then everything is closed. */
	static void goAndStay(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pc) {
		context.getInput().pressKey(InputConstants.KEY_F12);
		context.waitFor(minecraft -> minecraft.gui.screen() == null);
		world.getServer().runCommand("setblock 5 100 5 minecraft:air");
		world.getServer().runOnServer(server -> RiftTravel.prepare(server.overworld(), new BlockPos(5, 100, 5), false));
		world.getServer().runCommand("give @a minecraft:diamond 4");
		world.getServer().runCommand("tp @a 5.5 100 5.5 0 10");
		context.waitFor(_ -> PcManager.get().isTravelling(), 200);
		context.waitTicks(40);
		PcClientTest.command(context, "give @s minecraft:emerald 3");
		PcClientTest.command(context, "tp @s ~ ~ ~4");
		context.waitTicks(20);
		context.takeScreenshot("resume_before");
		var system = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
		long cpu = system.getProcessCpuTime(), wall = System.nanoTime();
		int pictures = context.computeOnClient(_ -> PcManager.get().picturesShown());
		context.waitTicks(160);
		double seconds = (System.nanoTime() - wall) / 1e9;
		CrtConsole.LOGGER.info("MEASURE outer game: {}% of a core, {} frames per second; inner pictures per second {}",
			Math.round((system.getProcessCpuTime() - cpu) / 1e7 / seconds), context.<Integer, RuntimeException>computeOnClient(minecraft -> minecraft.getFps()),
			Math.round((context.<Integer, RuntimeException>computeOnClient(_ -> PcManager.get().picturesShown()) - pictures) / seconds));
	}

	/** Quits from the second game's menu, which should end this one; the test only notes that. */
	static void quitOverThere(ClientGameTestContext context) {
		AtomicBoolean quit = new AtomicBoolean();
		context.runOnClient(_ -> {
			try {
				Field field = PcManager.class.getDeclaredField("quit");
				field.setAccessible(true);
				field.set(PcManager.get(), (Runnable) () -> quit.set(true));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitTicks(20);
		context.takeScreenshot("quit_menu");
		// The lowest button of the menu, on the large picture.
		int[] window = context.computeOnClient(minecraft -> new int[] {minecraft.getWindow().getScreenWidth(), minecraft.getWindow().getScreenHeight()});
		context.getInput().setCursorPos(window[0] / 2.0, window[1] * QUIT_BUTTON);
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitFor(_ -> quit.get(), 400);
	}

	/** Opens the world again: without any doing the player should be back in the second game, and find the way home. */
	static void goOn(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext world = save.open()) {
			context.waitFor(_ -> PcManager.get().isTravelling(), 1200);
			context.takeScreenshot("resume_starting");
			context.waitFor(_ -> PcManager.get().wantsMouseGrabbed(), 3600);
			context.waitTicks(60);
			context.takeScreenshot("resume_after");
			PcClientTest.command(context, "tp @s 5.5 100 5.5");
			context.waitFor(_ -> !PcManager.get().isTravelling(), 200);
			context.waitTicks(20);
			context.takeScreenshot("resume_home");
			world.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				if (player.getInventory().countItem(Items.DIAMOND) != 4 || player.getInventory().countItem(Items.EMERALD) != 3
						|| !player.blockPosition().equals(new BlockPos(5, 100, 5))) {
					throw new AssertionError("The traveller should be home at the rift with diamonds and emeralds");
				}
			});
		}
	}

	private static long gameTime(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> server.overworld().getGameTime());
	}
}
