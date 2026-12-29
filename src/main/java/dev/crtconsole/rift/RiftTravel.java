package dev.crtconsole.rift;

import dev.crtconsole.CrtConsole;
import dev.crtconsole.chest.WorldChest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Takes a player's things from one running Minecraft to the other.
 *
 * <p>On departure they go into a file both games know, then out of the player's inventory; on
 * arrival they come out of the file. The figure in the other game, which the traveller takes over,
 * has its own things put aside and its place remembered; it gets both back when the traveller
 * leaves again. A traveller who dies there wakes up at home; what they carried stays where they died. Each step is saved before the next, and a
 * number on the file and on the player tells after a crash whose turn it was: things that left a
 * player but never arrived come back when that player joins again.
 *
 * <p>Belongs to the server thread.
 */
public final class RiftTravel {
	/**
	 * Kept with the player. A player's own body is always the outer one: who comes out of the inner
	 * game is back in it. The figure in the inner game is only borrowed by who comes in from outside.
	 *
	 * <p>"Away" if the owner of this body is in the inner game; "Home", the place, "Aside", the things,
	 * and "Echo", the rift made for the arrival, of a borrowed figure; "Unknown", things this world does
	 * not know; "Departed", the number of the last departure.
	 */
	private static final AttachmentType<CompoundTag> STATE = AttachmentRegistry.<CompoundTag>builder()
		.persistent(CompoundTag.CODEC).copyOnDeath().buildAndRegister(CrtConsole.id("rift"));
	/** A player has to step out of a rift for this long before it takes them again. */
	private static final int STEP_OUT_TICKS = 10;

	/** How long a traveller sees their death before they wake up. */
	private static final int DEATH_TICKS = 40;

	private static final Map<UUID, Integer> lastInside = new HashMap<>();
	private static final Map<UUID, Death> deaths = new HashMap<>();

	private record Death(int wakeAt, GameType mode) {
	}

	private RiftTravel() {
	}

	/** Loads this class, and with it the registration above. */
	public static void init() {
	}

	/** A player is inside a rift whose lower half is at this place. Called every tick. */
	static void touch(ServerPlayer player, BlockPos pos, boolean outward) {
		MinecraftServer server = player.level().getServer();
		int now = server.getTickCount();
		Integer last = lastInside.put(player.getUUID(), now);
		RiftGate gate = RiftGate.Holder.gate;
		if (last != null && now >= last && now - last <= STEP_OUT_TICKS || player.isSpectator() || !player.isAlive()) {
			return;
		}
		if (gate == null || !gate.isOpen(outward) || !gate.isTraveller(player.getUUID())) {
			player.sendOverlayMessage(Component.translatable(outward ? "crtconsole.rift.closed_outward" : "crtconsole.rift.closed"));
			return;
		}
		// Not in the middle of the player's own tick.
		BlockPos rift = pos.immutable();
		server.execute(() -> depart(player, rift, gate, outward));
	}

	/** A player has died. If it was a traveller, they will wake up at home. */
	public static void died(ServerPlayer player) {
		RiftGate gate = RiftGate.Holder.gate;
		CompoundTag state = state(player);
		if (state.contains("Home") && gate != null && gate.isOpen(true) && gate.isTraveller(player.getUUID())) {
			deaths.put(player.getUUID(), new Death(player.level().getServer().getTickCount() + DEATH_TICKS, player.gameMode()));
		}
	}

	/** Once per server tick. */
	public static void tick(MinecraftServer server) {
		if (deaths.isEmpty()) {
			return;
		}
		RiftGate gate = RiftGate.Holder.gate;
		for (Map.Entry<UUID, Death> entry : Map.copyOf(deaths).entrySet()) {
			if (server.getTickCount() < entry.getValue().wakeAt()) {
				continue;
			}
			deaths.remove(entry.getKey());
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player != null && gate != null && gate.isOpen(true)) {
				// The traveller may have been quicker with the button, which makes a spectator of them in a hardcore world.
				player = revive(player);
				player.setGameMode(entry.getValue().mode());
				leave(player, null, gate, true);
			}
		}
	}

	/** Forgets what belongs to a world that is closed. */
	public static void serverStopped() {
		lastInside.clear();
		deaths.clear();
	}

	/** Brings a dead player back to life as the button on the death screen does, but without its punishment in a hardcore world. */
	private static ServerPlayer revive(ServerPlayer player) {
		if (player.isAlive()) {
			return player;
		}
		ServerPlayer revived = player.level().getServer().getPlayerList().respawn(player, false, Entity.RemovalReason.KILLED);
		revived.connection.player = revived;
		revived.connection.resetPosition();
		return revived;
	}

	private static void depart(ServerPlayer player, BlockPos pos, RiftGate gate, boolean outward) {
		if (player.isAlive() && !player.hasDisconnected()) {
			leave(player, pos, gate, outward);
		}
	}

	/** Sends a player with all they have to the other game, through the rift at a place or, if that is null, to wake up where they left it. */
	private static void leave(ServerPlayer player, @Nullable BlockPos pos, RiftGate gate, boolean outward) {
		MinecraftServer server = player.level().getServer();
		if (player.containerMenu != player.inventoryMenu) {
			player.closeContainer();
		} else {
			player.inventoryMenu.removed(player); // What lies in the crafting grid or on the pointer.
		}
		player.stopRiding();
		CompoundTag state = state(player);
		String id = UUID.randomUUID().toString();
		CompoundTag transit = new CompoundTag();
		transit.putString("Id", id);
		if (pos != null) {
			transit.put("Place", place(player, pos.getX(), pos.getY(), pos.getZ()));
		}
		transit.putInt("Selected", player.getInventory().getSelectedSlot());
		try {
			ListTag things = pack(server, player.getInventory());
			state.getListOrEmpty("Unknown").forEach(tag -> things.add(tag.copy()));
			transit.put("Items", things);
			write(transit);
		} catch (IOException | RuntimeException e) {
			CrtConsole.LOGGER.error("Cannot travel through the rift", e);
			player.sendSystemMessage(Component.translatable("crtconsole.rift.failed", String.valueOf(e.getMessage())));
			return;
		}
		player.getInventory().clearContent();
		state.remove("Unknown");
		state.putString("Departed", id);
		// Who goes out gives a borrowed figure back. Who goes further in will come through here again,
		// and the figure waits for them like a body of their own.
		Optional<CompoundTag> home = outward ? state.getCompound("Home") : Optional.empty();
		if (home.isPresent()) {
			ListTag aside = state.getListOrEmpty("Aside").copy();
			state.remove("Aside");
			state.remove("Home");
			// Whichever way the traveller leaves, the rift made for them has done its work.
			state.getCompound("Echo").ifPresent(echo -> closeEcho(level(server, echo), blockPos(echo)));
			state.remove("Echo");
			unpack(server, player, aside, state);
		} else if (!outward) {
			state.putBoolean("Away", true);
		}
		player.setAttached(STATE, state);
		if (pos != null) {
			closeEcho(player.level(), pos);
		}
		if (home.isPresent()) {
			CompoundTag place = home.get();
			player.teleportTo(level(server, place), place.getDoubleOr("X", 0), place.getDoubleOr("Y", 64), place.getDoubleOr("Z", 0), Set.of(),
				place.getFloatOr("Yaw", 0), place.getFloatOr("Pitch", 0), true);
			player.resetFallDistance();
			lastInside.put(player.getUUID(), server.getTickCount()); // Its place may be in a rift, which must not take it again.
			CrtConsole.LOGGER.info("The figure here is back at {}", player.blockPosition().toShortString());
		}
		server.getPlayerList().saveAll();
		CrtConsole.LOGGER.info(pos != null ? "Left through a rift" : "Left by death");
		gate.departed(outward);
	}

	/** Lets the traveller from the other game come out of the rift at the same place in this one, or wake up after they died there. */
	public static void arrive(ServerPlayer player, boolean fromOutside) {
		MinecraftServer server = player.level().getServer();
		CompoundTag transit;
		try {
			transit = NbtIo.readCompressed(file(), NbtAccounter.unlimitedHeap());
		} catch (IOException e) {
			CrtConsole.LOGGER.error("The traveller's things did not arrive", e);
			player.sendSystemMessage(Component.translatable("crtconsole.rift.failed", String.valueOf(e.getMessage())));
			return;
		}
		if (player.containerMenu != player.inventoryMenu) {
			player.closeContainer();
		}
		player = revive(player);
		player.stopRiding();

		CompoundTag state = state(player);
		// From inside, the traveller comes back into their own body, and what they bring joins what it has.
		// From outside they borrow the figure here, unless they have it already: if the games were closed
		// while they were here, what it carries is theirs.
		boolean borrow = fromOutside && !state.contains("Home");
		ListTag aside = state.getListOrEmpty("Aside").copy();
		try {
			if (borrow) {
				aside.addAll(pack(server, player.getInventory()));
			}
		} catch (IOException e) {
			CrtConsole.LOGGER.error("Cannot put the figure's own things aside", e);
			return; // Nothing has changed yet, and the traveller's things are still in the file.
		}
		if (borrow) {
			player.getInventory().clearContent();
		}
		if (!aside.isEmpty()) {
			state.put("Aside", aside);
		}
		state.remove("Departed");
		state.remove("Away");
		if (borrow) {
			state.put("Home", place(player, player.getX(), player.getY(), player.getZ()));
		}
		boolean hadThings = !player.getInventory().isEmpty();
		unpack(server, player, transit.getListOrEmpty("Items"), state);
		Optional<CompoundTag> place = transit.getCompound("Place");
		BlockPos exit = null;
		if (place.isPresent()) {
			ServerLevel level = level(server, place.get());
			BlockPos wish = blockPos(place.get());
			exit = prepare(level, wish, fromOutside);
			if (borrow && level.getBlockState(exit).getValue(RiftBlock.KIND) == RiftBlock.Kind.ECHO) {
				CompoundTag echo = place.get().copy();
				echo.putDouble("Y", exit.getY());
				state.put("Echo", echo);
			} else if (!fromOutside && level.getBlockState(exit).getValue(RiftBlock.KIND) == RiftBlock.Kind.ECHO) {
				RiftBlock.open(level, exit, RiftBlock.Kind.FADING, fromOutside); // Home again: nobody needs it for the way back.
			}
		}
		if (!hadThings) {
			player.getInventory().setSelectedSlot(Math.clamp(transit.getIntOr("Selected", 0), 0, 8));
		}
		player.setAttached(STATE, state);

		lastInside.put(player.getUUID(), server.getTickCount());
		if (exit != null) {
			CompoundTag at = place.get();
			player.teleportTo(level(server, at), exit.getX() + 0.5, exit.getY(), exit.getZ() + 0.5, Set.of(), at.getFloatOr("Yaw", 0), at.getFloatOr("Pitch", 0), true);
			player.resetFallDistance();
		} else {
			player.sendOverlayMessage(Component.translatable("crtconsole.rift.woke_up"));
		}
		server.getPlayerList().saveAll();
		try {
			Files.deleteIfExists(file());
		} catch (IOException e) {
			CrtConsole.LOGGER.warn("Cannot remove {}", file(), e);
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.25F, 1);
		CrtConsole.LOGGER.info("Arrived at {}", player.blockPosition().toShortString());
	}

	/** Whether a player's owner has left through a rift and is in the other game. */
	public static boolean isAway(ServerPlayer player) {
		return state(player).getBooleanOr("Away", false);
	}

	/** An earlier version took the outer body for a borrowed one when someone came out of the inner game: puts that right. */
	private static void giveBackOwnThings(ServerPlayer player) {
		CompoundTag state = state(player);
		if (state.getBooleanOr("FromOutside", true)) {
			return;
		}
		ListTag aside = state.getListOrEmpty("Aside").copy();
		for (String key : new String[] {"FromOutside", "Home", "Aside", "Echo"}) {
			state.remove(key);
		}
		unpack(player.level().getServer(), player, aside, state);
		player.setAttached(STATE, state);
		CrtConsole.LOGGER.info("Gave {} stacks back that were put aside", aside.size());
	}

	/** Gives a player's things back if they left through a rift and never arrived. */
	public static void joined(ServerPlayer player) {
		giveBackOwnThings(player);
		lastInside.put(player.getUUID(), player.level().getServer().getTickCount()); // Whoever stands in a rift has to step out first.
		if (!player.isAlive() && state(player).contains("Home")) {
			// A traveller who quit on the death screen. The other game needs a moment until it can take them.
			deaths.put(player.getUUID(), new Death(player.level().getServer().getTickCount() + 5 * DEATH_TICKS, player.gameMode()));
		}
		String departed = state(player).getStringOr("Departed", "");
		if (departed.isEmpty()) {
			return;
		}
		try {
			if (Files.exists(file())) {
				CompoundTag transit = NbtIo.readCompressed(file(), NbtAccounter.unlimitedHeap());
				if (departed.equals(transit.getStringOr("Id", ""))) {
					CompoundTag state = state(player);
					state.remove("Departed");
					state.remove("Away");
					unpack(player.level().getServer(), player, transit.getListOrEmpty("Items"), state);
					player.setAttached(STATE, state);
					player.level().getServer().getPlayerList().saveAll();
					Files.delete(file());
					return;
				}
			}
		} catch (IOException e) {
			CrtConsole.LOGGER.error("Cannot look for things left in a rift", e);
		}
	}

	/** Makes sure there is a rift one can safely come out of, and returns where: the place itself or, where that cannot be touched, one above. A new one leads back outward or inward. */
	public static BlockPos prepare(ServerLevel level, BlockPos wish, boolean outward) {
		BlockPos pos = wish.atY(Math.clamp(wish.getY(), level.getMinY() + 1, level.getMaxY() - 2));
		while (pos.getY() < level.getMaxY() - 2 && !(isRiftOrFree(level, pos) && isRiftOrFree(level, pos.above()))) {
			pos = pos.above();
		}
		if (level.getBlockState(pos).is(CrtConsole.RIFT)) {
			return pos;
		}
		shutOutLava(level, pos);
		boolean walledIn = true;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			walledIn &= isSolid(level, pos.relative(side)) || isSolid(level, pos.relative(side).above());
		}
		if (walledIn) {
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
				if (canReplace(level, near)) {
					level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
				}
			}
		}
		if (!isSolid(level, pos.below()) && !isSolid(level, pos.below(2)) && !isSolid(level, pos.below(3))) {
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, -1, 1))) {
				if (!isSolid(level, near) && canReplace(level, near)) {
					level.setBlockAndUpdate(near, Blocks.OBSIDIAN.defaultBlockState());
				}
			}
		}
		RiftBlock.open(level, pos, RiftBlock.Kind.ECHO, outward);
		return pos;
	}

	/** If there is lava around a place, walls it off with obsidian and drains the room within. */
	private static void shutOutLava(ServerLevel level, BlockPos pos) {
		boolean lava = false;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
			lava |= level.getFluidState(near).is(FluidTags.LAVA);
		}
		if (!lava) {
			return;
		}
		// The walls first, so that nothing flows in. Where there is air already it stays open.
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
			if (!isInRoom(pos, near) && !level.getFluidState(near).isEmpty() && canReplace(level, near)) {
				level.setBlockAndUpdate(near, Blocks.OBSIDIAN.defaultBlockState());
			}
		}
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1))) {
			if (!level.getFluidState(near).isEmpty() && canReplace(level, near)) {
				level.setBlockAndUpdate(near, Blocks.AIR.defaultBlockState());
			}
		}
	}

	private static boolean isInRoom(BlockPos pos, BlockPos near) {
		return Math.abs(near.getX() - pos.getX()) <= 1 && Math.abs(near.getZ() - pos.getZ()) <= 1 && near.getY() >= pos.getY() && near.getY() <= pos.getY() + 1;
	}

	private static boolean isSolid(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Not bedrock and the like, and nothing that holds something, such as a chest. */
	private static boolean canReplace(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0;
	}

	private static boolean isRiftOrFree(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).is(CrtConsole.RIFT) || canReplace(level, pos);
	}

	private static CompoundTag place(ServerPlayer player, double x, double y, double z) {
		CompoundTag place = new CompoundTag();
		place.putString("Dimension", player.level().dimension().identifier().toString());
		place.putDouble("X", x);
		place.putDouble("Y", y);
		place.putDouble("Z", z);
		place.putFloat("Yaw", player.getYRot());
		place.putFloat("Pitch", player.getXRot());
		return place;
	}

	private static BlockPos blockPos(CompoundTag place) {
		return BlockPos.containing(place.getDoubleOr("X", 0), place.getDoubleOr("Y", 64), place.getDoubleOr("Z", 0));
	}

	private static void closeEcho(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(CrtConsole.RIFT) && state.getValue(RiftBlock.KIND) == RiftBlock.Kind.ECHO) {
			RiftBlock.close(level, pos);
		}
	}

	private static ServerLevel level(MinecraftServer server, CompoundTag place) {
		ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(place.getStringOr("Dimension", "minecraft:overworld"))));
		return level != null ? level : server.overworld();
	}

	private static CompoundTag state(ServerPlayer player) {
		CompoundTag state = player.getAttached(STATE);
		return state == null ? new CompoundTag() : state.copy();
	}

	/** All a player has with them, worn and held things included, each with its slot. */
	private static ListTag pack(MinecraftServer server, Inventory inventory) throws IOException {
		RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		ListTag list = new ListTag();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.isEmpty()) {
				CompoundTag entry = new CompoundTag();
				entry.putInt("Slot", slot);
				entry.put("Item", ItemStack.CODEC.encodeStart(ops, stack).getOrThrow(IOException::new));
				list.add(entry);
			}
		}
		return list;
	}

	/** Puts things into their slots, or where there is room. Those this world does not know wait in the player's state. */
	private static void unpack(MinecraftServer server, ServerPlayer player, ListTag things, CompoundTag state) {
		RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		Inventory inventory = player.getInventory();
		ListTag unknown = state.getListOrEmpty("Unknown").copy();
		for (Tag tag : things) {
			CompoundTag entry = (CompoundTag) tag;
			Optional<ItemStack> stack = ItemStack.CODEC.parse(ops, entry.getCompoundOrEmpty("Item")).result();
			int slot = entry.getIntOr("Slot", -1);
			if (stack.isEmpty()) {
				unknown.add(entry.copy());
			} else if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty()) {
				inventory.setItem(slot, stack.get());
			} else {
				inventory.placeItemBackInInventory(stack.get(), Prediction.SERVER_ONLY); // Drops what does not fit.
			}
		}
		if (!unknown.isEmpty()) {
			state.put("Unknown", unknown);
		}
	}

	private static void write(CompoundTag transit) throws IOException {
		Files.createDirectories(WorldChest.folder());
		Path temp = file().resolveSibling("rift.nbt.tmp");
		NbtIo.writeCompressed(transit, temp);
		Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static Path file() {
		return WorldChest.folder().resolve("rift.nbt");
	}
}
