package dev.crtconsole.chest;

import com.mojang.serialization.Dynamic;
import dev.crtconsole.CrtConsole;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The one chest behind all world chests: the same contents in every world of this game folder and
 * in the second Minecraft on a PC. The contents are in a file of their own, not in a world.
 *
 * <p>Only one Minecraft at a time may have it open, which a lock on a file ensures; it reads the
 * contents when its first player opens the chest and writes them at every change. So nothing can
 * be taken out twice. An item this world does not know, from a mod or data pack it lacks, stays
 * in the file untouched.
 *
 * <p>Belongs to the server thread.
 */
public final class WorldChest extends SimpleContainer {
	/** The system property with the folder of the contents, for a Minecraft that runs inside another one. */
	public static final String FOLDER_PROPERTY = "crtconsole.pc.shared";

	private static final int SIZE = 27;
	private static final double REACH = 8;
	private static @Nullable WorldChest open;

	private final MinecraftServer server;
	private final FileChannel lockFile;
	private final Map<UUID, BlockPos> users = new HashMap<>();
	private final ListTag unknown = new ListTag();
	private boolean loading = true;

	/** Where the contents are. */
	public static Path folder() {
		String folder = System.getProperty(FOLDER_PROPERTY);
		return folder != null ? Path.of(folder) : FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().resolve(CrtConsole.MOD_ID);
	}

	/** Opens the chest for a player who used the block at this place. */
	public static void open(ServerPlayer player, BlockPos pos) {
		if (player.containerMenu != player.inventoryMenu) {
			player.closeContainer(); // It may be this very chest, which would then be released below.
		}
		if (open == null) {
			try {
				open = load(player.level().getServer());
			} catch (IOException | RuntimeException e) {
				// Leave the file alone: what cannot be read must not be overwritten.
				CrtConsole.LOGGER.error("Cannot open the world chest", e);
				player.sendSystemMessage(Component.translatable("crtconsole.world_chest.failed", String.valueOf(e.getMessage())));
				return;
			}
			if (open == null) {
				player.sendOverlayMessage(Component.translatable("crtconsole.world_chest.in_use"));
				return;
			}
		}
		WorldChest chest = open;
		player.openMenu(new SimpleMenuProvider((id, inventory, _) -> {
			chest.users.put(player.getUUID(), pos.immutable());
			return ChestMenu.threeRows(id, inventory, chest);
		}, Component.translatable("block.crtconsole.world_chest")));
		if (chest.users.isEmpty()) {
			chest.release();
			return;
		}
		player.level().playSound(null, pos, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1);
	}

	/** Lets go of the chest when a world is closed, whoever still had it open. */
	public static void serverStopped(MinecraftServer server) {
		if (open != null && open.server == server) {
			open.release();
		}
	}

	private WorldChest(MinecraftServer server, FileChannel lockFile) {
		super(SIZE);
		this.server = server;
		this.lockFile = lockFile;
	}

	/** Returns null if another Minecraft has the chest open. */
	private static @Nullable WorldChest load(MinecraftServer server) throws IOException {
		Files.createDirectories(folder());
		FileChannel lockFile = FileChannel.open(folder().resolve("world_chest.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
		try {
			FileLock lock = lockFile.tryLock();
			if (lock == null) {
				lockFile.close();
				return null;
			}
			WorldChest chest = new WorldChest(server, lockFile);
			chest.read();
			return chest;
		} catch (IOException | RuntimeException e) {
			lockFile.close();
			throw e;
		}
	}

	private void read() throws IOException {
		if (Files.exists(file())) {
			CompoundTag root = NbtIo.readCompressed(file(), NbtAccounter.unlimitedHeap());
			int current = dataVersion(), written = root.getIntOr("DataVersion", current);
			if (written > current) {
				throw new IOException("a newer Minecraft has written its contents");
			}
			RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			for (Tag tag : root.getListOrEmpty("Items")) {
				CompoundTag entry = (CompoundTag) tag;
				Tag item = entry.getCompoundOrEmpty("Item");
				if (written < current) {
					item = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, item), written, current).getValue();
				}
				Optional<ItemStack> stack = ItemStack.CODEC.parse(ops, item).result();
				int slot = freeSlot(entry.getIntOr("Slot", 0));
				if (stack.isPresent() && slot >= 0) {
					items.set(slot, stack.get());
				} else {
					CompoundTag kept = new CompoundTag();
					kept.putInt("Slot", entry.getIntOr("Slot", 0));
					kept.put("Item", item);
					unknown.add(kept);
				}
			}
		}
		loading = false;
	}

	/** The wished slot if it is empty, else the first empty one, or -1. An item once unknown may find its slot taken. */
	private int freeSlot(int wish) {
		if (wish >= 0 && wish < SIZE && items.get(wish).isEmpty()) {
			return wish;
		}
		for (int slot = 0; slot < SIZE; slot++) {
			if (items.get(slot).isEmpty()) {
				return slot;
			}
		}
		return -1;
	}

	private void write() throws IOException {
		RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		ListTag list = new ListTag();
		for (int slot = 0; slot < SIZE; slot++) {
			ItemStack stack = items.get(slot);
			if (!stack.isEmpty()) {
				CompoundTag entry = new CompoundTag();
				entry.putInt("Slot", slot);
				entry.put("Item", ItemStack.CODEC.encodeStart(ops, stack).getOrThrow(IOException::new));
				list.add(entry);
			}
		}
		// After the known ones, which keep their slots when the file is read.
		unknown.forEach(entry -> list.add(entry.copy()));
		CompoundTag root = new CompoundTag();
		root.putInt("DataVersion", dataVersion());
		root.put("Items", list);
		Path temp = file().resolveSibling("world_chest.nbt.tmp");
		NbtIo.writeCompressed(root, temp);
		Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (loading) {
			return;
		}
		try {
			write();
		} catch (IOException e) {
			CrtConsole.LOGGER.error("Cannot save the world chest", e);
			for (UUID user : users.keySet()) {
				ServerPlayer player = server.getPlayerList().getPlayer(user);
				if (player != null) {
					player.sendSystemMessage(Component.translatable("crtconsole.world_chest.failed", String.valueOf(e.getMessage())));
				}
			}
		}
	}

	@Override
	public boolean stillValid(Player player) {
		BlockPos pos = users.get(player.getUUID());
		return pos != null && player.level().getBlockState(pos).is(CrtConsole.WORLD_CHEST)
			&& player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= REACH * REACH;
	}

	@Override
	public void stopOpen(ContainerUser user) {
		super.stopOpen(user);
		if (!(user instanceof ServerPlayer player)) {
			return;
		}
		BlockPos pos = users.remove(player.getUUID());
		if (pos != null) {
			player.level().playSound(null, pos, SoundEvents.ENDER_CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1);
		}
		if (users.isEmpty() && open == this) {
			// The player's own inventory changed along with the chest: save it as well, or a crash
			// before the next autosave would bring items back that are in the chest already.
			server.getPlayerList().saveAll();
			release();
		}
	}

	private void release() {
		if (open == this) {
			open = null;
		}
		try {
			lockFile.close();
		} catch (IOException e) {
			CrtConsole.LOGGER.warn("Cannot release the world chest", e);
		}
	}

	private static Path file() {
		return folder().resolve("world_chest.nbt");
	}

	private static int dataVersion() {
		return SharedConstants.getCurrentVersion().dataVersion().version();
	}
}
