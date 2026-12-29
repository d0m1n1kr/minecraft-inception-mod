package dev.crtconsole.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.chest.WorldChest;
import dev.crtconsole.rift.RiftBlock;
import dev.crtconsole.rift.RiftGate;
import dev.crtconsole.rift.RiftTravel;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Rift shards, and coming out of a rift in bad places. Needs no second Minecraft: the way there is only pretended. */
public class RiftPlacesTest implements FabricClientGameTest {
	private static volatile boolean open, travels;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("CRTCONSOLE_TEST_PC") != null || System.getenv("CRTCONSOLE_SHOWCASE") != null) {
			return;
		}
		context.runOnClient(minecraft -> minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
		RiftGate real = RiftGate.Holder.gate;
		RiftGate.Holder.gate = new RiftGate() {
			@Override
			public boolean isOpen(boolean outward) {
				return open;
			}

			@Override
			public boolean isTraveller(UUID player) {
				return travels;
			}

			@Override
			public void departed(boolean outward) {
			}
		};
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("fill -3 99 -3 3 99 12 minecraft:smooth_stone");
			world.getServer().runCommand("tp @a 0.5 100 0.5 0 45");
			world.getConnection().waitForChunksRender();
			recipes(world);
			shard(context, world);
			closedWhileAway(context, world);
			throughThreeGames(context, world);
			oldStateIsPutRight(world);
			lava(context, world);
			world.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				fill(level, new BlockPos(20, 120, 0), 5, Blocks.STONE);
				BlockPos rock = new BlockPos(20, 120, 0);
				check(RiftTravel.prepare(level, rock, false).equals(rock) && level.getBlockState(rock.east()).isAir() && level.getBlockState(rock.north().above()).isAir()
					&& level.getBlockState(rock.below()).is(Blocks.STONE), "In rock there should be a small room");
				BlockPos chest = new BlockPos(40, 120, 0);
				level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
				check(RiftTravel.prepare(level, chest, false).equals(chest.above()) && level.getBlockState(chest).is(Blocks.CHEST), "A chest should stay, with the way out above it");
				BlockPos air = new BlockPos(60, 120, 0);
				check(RiftTravel.prepare(level, air, false).equals(air) && level.getBlockState(air.below()).is(Blocks.OBSIDIAN), "High up there should be a floor");
			});
		} finally {
			RiftGate.Holder.gate = real;
		}
	}

	private static void recipes(TestSingleplayerContext world) {
		Item i = Items.IRON_INGOT, o = Items.OBSIDIAN, e = Items.ENDER_PEARL, p = Items.OAK_PLANKS, n = Items.AIR;
		crafts(world, "crtconsole:pc", i, i, i, Items.GLASS_PANE, Items.CRAFTING_TABLE, i, p, p, p);
		crafts(world, "crtconsole:world_chest", o, e, o, e, Items.CHEST, e, o, e, o);
		crafts(world, "crtconsole:rift_shard", n, Items.REDSTONE, n, Items.AMETHYST_SHARD, e, n, n, n, n);
	}

	private static void crafts(TestSingleplayerContext world, String result, Item... grid) {
		world.getServer().runOnServer(server -> {
			CraftingInput input = CraftingInput.of(3, 3, List.of(grid).stream().map(ItemStack::new).toList());
			String made = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld())
				.map(recipe -> recipe.value().assemble(input).toString()).orElse("nothing");
			check(made.contains(result), "The recipe of " + result + " makes " + made);
		});
	}

	private static void shard(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("give @a crtconsole:rift_shard 2");
		context.waitTicks(5);
		open = false;
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(10);
		context.takeScreenshot("rift_shard_without_other_world");
		world.getServer().runOnServer(server -> check(shards(server.getPlayerList().getPlayers().getFirst()) == 2, "A shard should not be wasted while rifts lead nowhere"));
		open = true;
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(10);
		context.takeScreenshot("rift_shard_used");
		world.getServer().runOnServer(server -> {
			check(shards(server.getPlayerList().getPlayers().getFirst()) == 1, "One shard should be used up");
			check(hasRift(server.overworld(), false) && !hasRift(server.overworld(), true), "The shard should open a rift inward");
		});
		world.getServer().runCommand("tp @a 0.5 100 6.5 0 45");
		context.waitTicks(5);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(5);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(5);
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitTicks(5);
		world.getServer().runOnServer(server -> check(hasRift(server.overworld(), true), "A sneaking player should open it outward"));
	}

	private static boolean hasRift(ServerLevel level, boolean outward) {
		for (BlockPos pos : BlockPos.betweenClosed(-3, 100, -3, 3, 100, 12)) {
			BlockState state = level.getBlockState(pos);
			if (state.is(CrtConsole.RIFT) && level.getBlockState(pos.above()).is(CrtConsole.RIFT) && state.getValue(RiftBlock.OUTWARD) == outward) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The games were closed while the traveller was in the other one. Later they go there again with
	 * new things: those join the old ones, and the figure's own stay apart. One player plays both sides.
	 */
	private static void closedWhileAway(ClientGameTestContext context, TestSingleplayerContext world) {
		Path file = WorldChest.folder().resolve("rift.nbt"), copy = WorldChest.folder().resolve("rift_test.nbt");
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a minecraft:diamond 2");
		world.getServer().runCommand("setblock 0 100 10 minecraft:air");
		world.getServer().runOnServer(server -> RiftTravel.prepare(server.overworld(), new BlockPos(0, 100, 10), false));
		travels = true;
		world.getServer().runCommand("tp @a 0.5 100 10.5");
		context.waitTicks(10);
		travels = false;
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			try {
				check(player.getInventory().isEmpty(), "The diamonds should be on their way");
				Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
				check(RiftTravel.isAway(player), "Who goes in leaves their body");
				player.getInventory().add(new ItemStack(Items.STICK, 1));
				RiftTravel.arrive(player, false); // Back in the own body, which keeps what it has.
				check(player.getInventory().countItem(Items.STICK) == 1 && player.getInventory().countItem(Items.DIAMOND) == 2 && !RiftTravel.isAway(player),
					"What comes out of the inner game should join what the body has");
				player.getInventory().clearContent();
				player.getInventory().add(new ItemStack(Items.DIRT, 5));
				Files.copy(copy, file, StandardCopyOption.REPLACE_EXISTING);
				server.overworld().setBlockAndUpdate(new BlockPos(0, 101, 10), Blocks.AIR.defaultBlockState());
				RiftTravel.arrive(player, true); // Now a visitor in a figure that owns dirt ...
				check(isRift(server.overworld(), 0), "A rift should have opened for the arrival");
				check(player.getInventory().countItem(Items.DIAMOND) == 2 && player.getInventory().countItem(Items.DIRT) == 0, "The figure's dirt should be put aside");
				Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
				RiftTravel.arrive(player, true); // ... and once more, without having left.
				check(player.getInventory().countItem(Items.DIAMOND) == 4 && player.getInventory().countItem(Items.DIRT) == 0, "Old and new things should be together");
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		});
		travels = true;
		world.getServer().runCommand("tp @a 0.5 100 5.5");
		context.waitTicks(20);
		// Back through another rift: the one made for the arrival must not stay behind.
		world.getServer().runOnServer(server -> RiftTravel.prepare(server.overworld(), new BlockPos(3, 100, 10), true));
		world.getServer().runCommand("tp @a 3.5 100 10.5");
		context.waitTicks(10);
		travels = false;
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			check(player.getInventory().countItem(Items.DIAMOND) == 0 && player.getInventory().countItem(Items.DIRT) == 5, "The figure should have its dirt again");
			check(!isRift(server.overworld(), 0), "The rift made for the arrival should be gone");
			try {
				Files.deleteIfExists(file);
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		});
	}

	/**
	 * The middle one of three games: a traveller comes in from outside, goes further in, comes back
	 * from there and leaves outward. The figure waits meanwhile and has its things and place again at last.
	 */
	private static void throughThreeGames(ClientGameTestContext context, TestSingleplayerContext world) {
		Path file = WorldChest.folder().resolve("rift.nbt"), copy = WorldChest.folder().resolve("rift_test.nbt");
		world.getServer().runCommand("fill -3 100 3 3 101 12 minecraft:air");
		world.getServer().runOnServer(server -> {
			RiftTravel.prepare(server.overworld(), new BlockPos(-2, 100, 10), true);
			RiftTravel.prepare(server.overworld(), new BlockPos(2, 100, 10), false);
		});
		world.getServer().runCommand("tp @a 0.5 100 4.5 0 5");
		context.waitTicks(10);
		context.takeScreenshot("rift_out_and_in");
		// The traveller's luggage: two diamonds, sent off by the same player.
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a minecraft:diamond 2");
		travels = true;
		world.getServer().runCommand("tp @a 2.5 100 10.5");
		context.waitTicks(10);
		travels = false;
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			try {
				Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
				RiftTravel.arrive(player, false);
				player.getInventory().clearContent();
				player.getInventory().add(new ItemStack(Items.DIRT, 5));
				Files.move(copy, file, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		});
		world.getServer().runCommand("tp @a 0.5 100 1.5"); // The figure's place.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			RiftTravel.arrive(player, true);
			check(player.getInventory().countItem(Items.DIAMOND) == 2, "The traveller should have come in from outside");
		});
		stepInto(context, world, "2.5 100 10.5"); // Further in.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			check(player.getInventory().isEmpty() && RiftTravel.isAway(player), "The figure should wait for the traveller to come back");
			RiftTravel.arrive(player, false);
			check(player.getInventory().countItem(Items.DIAMOND) == 2, "The traveller should be back from the inner game");
		});
		stepInto(context, world, "-1.5 100 10.5"); // Out.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			check(player.getInventory().countItem(Items.DIRT) == 5 && player.getInventory().countItem(Items.DIAMOND) == 0
				&& player.blockPosition().equals(new BlockPos(0, 100, 1)) && !RiftTravel.isAway(player), "The figure should have its dirt and be in its place again");
			try {
				Files.deleteIfExists(file);
			} catch (IOException e) {
				throw new AssertionError(e);
			}
		});
	}

	private static boolean isRift(ServerLevel level, int x) {
		return level.getBlockState(new BlockPos(x, 100, 10)).is(CrtConsole.RIFT);
	}

	/** Version 0.1.0 before its release could put the things of the outer body aside. They must come back. */
	private static void oldStateIsPutRight(TestSingleplayerContext world) {
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("give @a minecraft:emerald 7");
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			try {
				Field field = RiftTravel.class.getDeclaredField("STATE");
				field.setAccessible(true);
				@SuppressWarnings("unchecked")
				AttachmentType<CompoundTag> type = (AttachmentType<CompoundTag>) field.get(null);
				CompoundTag item = new CompoundTag();
				item.putString("id", "minecraft:diamond");
				item.putInt("count", 6);
				CompoundTag entry = new CompoundTag();
				entry.putInt("Slot", 0);
				entry.put("Item", item);
				ListTag aside = new ListTag();
				aside.add(entry);
				CompoundTag state = new CompoundTag();
				state.put("Aside", aside);
				state.put("Home", new CompoundTag());
				state.putBoolean("FromOutside", false);
				player.setAttached(type, state);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
			RiftTravel.joined(player);
			RiftTravel.joined(player);
			check(player.getInventory().countItem(Items.DIAMOND) == 6 && player.getInventory().countItem(Items.EMERALD) == 7, "Own things should come back, once");
		});
	}

	private static void stepInto(ClientGameTestContext context, TestSingleplayerContext world, String rift) {
		world.getServer().runCommand("tp @a 0.5 100 4.5");
		context.waitTicks(20);
		travels = true;
		world.getServer().runCommand("tp @a " + rift);
		context.waitTicks(10);
		travels = false;
	}

	private static int shards(ServerPlayer player) {
		return player.getInventory().countItem(CrtConsole.RIFT_SHARD);
	}

	private static void lava(ClientGameTestContext context, TestSingleplayerContext world) {
		BlockPos deep = new BlockPos(0, 130, 40), shore = new BlockPos(0, 151, 40);
		world.getServer().runOnServer(server -> {
			ServerLevel level = server.overworld();
			fill(level, deep, 6, Blocks.STONE);
			fill(level, deep, 5, Blocks.LAVA);
			fill(level, shore.below(4), 6, Blocks.STONE);
			fill(level, shore.below(4), 5, Blocks.LAVA);
			for (BlockPos pos : BlockPos.betweenClosed(shore.offset(-6, 0, -6), shore.offset(6, 2, 6))) {
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); // An open lake whose surface is right below the rift.
			}
			check(RiftTravel.prepare(level, deep, false).equals(deep) && RiftTravel.prepare(level, shore, false).equals(shore), "Lava should not move the way out");
		});
		for (BlockPos pos : new BlockPos[] {deep, shore}) {
			world.getServer().runCommand("tp @a " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() + 0.5) + " 0 20");
			context.waitTicks(100); // Lava flows slowly.
			context.takeScreenshot("rift_in_lava_" + pos.getY());
			world.getServer().runOnServer(server -> {
				ServerLevel level = server.overworld();
				for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
					check(!level.getFluidState(near).is(FluidTags.LAVA), "There is lava at " + near + ", next to the rift at " + pos);
				}
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				check(player.getHealth() == player.getMaxHealth() && !player.isOnFire() && player.blockPosition().equals(pos), "The traveller should be safe at " + pos);
			});
		}
	}

	private static void fill(ServerLevel level, BlockPos center, int radius, net.minecraft.world.level.block.Block block) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
			level.setBlock(pos, block.defaultBlockState(), 2);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
