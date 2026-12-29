package dev.crtconsole.rift;

import dev.crtconsole.CrtConsole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/** Opens rifts by chance near the player while the other Minecraft has a world open, and one beside the PC. */
public final class RiftSpawner {
	/** One rift in this time on average, and none within this distance of another. */
	private static final int AVERAGE_TICKS = 45 * 60 * 20;
	private static final int APART = 32;
	private static final int NEAREST = 8, FARTHEST = 24, HEIGHT_SEARCH = 10, TRIES = 20;

	private RiftSpawner() {
	}

	/** Once per server tick. */
	public static void tick(MinecraftServer server) {
		RiftGate gate = RiftGate.Holder.gate;
		if (gate == null || !gate.isOpen(false) && !gate.isOpen(true) || server.overworld().getRandom().nextInt(AVERAGE_TICKS) != 0) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (gate.isTraveller(player.getUUID()) && !isRiftNear(player.level(), player.blockPosition())) {
				boolean both = gate.isOpen(false) && gate.isOpen(true);
				openNear(player, both ? player.getRandom().nextBoolean() : gate.isOpen(true));
			}
		}
	}

	private static boolean isRiftNear(ServerLevel level, BlockPos center) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-APART, -HEIGHT_SEARCH, -APART), center.offset(APART, HEIGHT_SEARCH, APART))) {
			if (level.isLoaded(pos) && level.getBlockState(pos).is(CrtConsole.RIFT)) {
				return true;
			}
		}
		return false;
	}

	/** Opens a fading rift some steps away from a player. Returns its place, or null if none was found. */
	public static @Nullable BlockPos openNear(ServerPlayer player, boolean outward) {
		ServerLevel level = player.level();
		RandomSource random = level.getRandom();
		for (int i = 0; i < TRIES; i++) {
			double angle = random.nextDouble() * 2 * Math.PI, distance = NEAREST + random.nextDouble() * (FARTHEST - NEAREST);
			BlockPos start = player.blockPosition().offset((int) Math.round(Math.cos(angle) * distance), 0, (int) Math.round(Math.sin(angle) * distance));
			BlockPos pos = standingPlace(level, start, HEIGHT_SEARCH);
			if (pos != null) {
				RiftBlock.open(level, pos, RiftBlock.Kind.FADING, outward);
				player.sendOverlayMessage(Component.translatable(outward ? "crtconsole.rift.opened_outward" : "crtconsole.rift.opened_inward"));
				return pos;
			}
		}
		return null;
	}

	/** Opens a lasting rift inward beside a block, a PC, unless there is one nearby. */
	public static void openBeside(ServerLevel level, BlockPos block, Direction side) {
		for (BlockPos near : BlockPos.betweenClosed(block.offset(-4, -4, -4), block.offset(4, 4, 4))) {
			if (level.getBlockState(near).is(CrtConsole.RIFT) && !level.getBlockState(near).getValue(RiftBlock.OUTWARD)) {
				return;
			}
		}
		for (Direction direction : new Direction[] {side, side.getOpposite(), side.getClockWise(), side.getCounterClockWise()}) {
			for (int distance = 2; distance <= 3; distance++) {
				BlockPos pos = standingPlace(level, block.relative(direction, distance), 3);
				if (pos != null) {
					RiftBlock.open(level, pos, RiftBlock.Kind.STABLE, false);
					return;
				}
			}
		}
	}

	/** The place nearest in height with solid ground and two blocks of air. */
	private static @Nullable BlockPos standingPlace(ServerLevel level, BlockPos start, int range) {
		if (!level.isLoaded(start)) {
			return null;
		}
		for (int step = 0; step <= 2 * range; step++) {
			BlockPos pos = start.above(step % 2 == 0 ? -step / 2 : (step + 1) / 2);
			if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
					&& level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
				return pos;
			}
		}
		return null;
	}
}
