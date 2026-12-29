package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.chest.WorldChest;
import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Puts items into the world chest in one world and takes them out in another. */
public class WorldChestTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("CRTCONSOLE_TEST_PC") != null || System.getenv("CRTCONSOLE_SHOWCASE") != null) {
			return;
		}
		clear();
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("give @a minecraft:diamond_sword[custom_name=\"Wanderer\",enchantments={\"minecraft:sharpness\":5}]");
			world.getServer().runCommand("give @a minecraft:diamond 12");
			openChest(context, world);
			// The first two slots of the hotbar come after 27 of the chest and 27 of the inventory.
			inMenu(world, menu -> {
				move(world, menu, 54);
				move(world, menu, 55);
			});
			context.waitTicks(5);
			context.takeScreenshot("world_chest");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			openChest(context, world);
			inMenu(world, menu -> {
				ItemStack sword = menu.getSlot(0).getItem(), diamonds = menu.getSlot(1).getItem();
				if (!sword.is(Items.DIAMOND_SWORD) || !sword.getHoverName().getString().equals("Wanderer") || !sword.isEnchanted()
						|| !diamonds.is(Items.DIAMOND) || diamonds.getCount() != 12) {
					throw new AssertionError("The other world should find the sword and 12 diamonds, not " + sword + " and " + diamonds);
				}
				move(world, menu, 0);
			});
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			openChest(context, world);
			inMenu(world, menu -> {
				if (!menu.getSlot(0).getItem().isEmpty() || menu.getSlot(1).getItem().getCount() != 12) {
					throw new AssertionError("Only the diamonds should be left");
				}
			});
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
		}
		clear();
	}

	static void clear() {
		try {
			Files.deleteIfExists(WorldChest.folder().resolve("world_chest.nbt"));
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	private static void openChest(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("fill -2 99 -2 2 99 4 minecraft:smooth_stone");
		world.getServer().runCommand("setblock 0 100 2 crtconsole:world_chest[facing=north]");
		world.getServer().runCommand("tp @a 0.5 100 0.5 0 30");
		world.getConnection().waitForChunksRender();
		context.waitTicks(5);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitForScreen(ContainerScreen.class);
	}

	private static void inMenu(TestSingleplayerContext world, Consumer<AbstractContainerMenu> action) {
		world.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst().containerMenu));
	}

	private static void move(TestSingleplayerContext world, AbstractContainerMenu menu, int slot) {
		Player player = world.getConnection().getServerPlayer();
		menu.quickMoveStack(player, slot);
	}
}
