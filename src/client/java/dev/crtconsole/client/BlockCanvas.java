package dev.crtconsole.client;

import dev.crtconsole.CrtConsole;
import dev.crtconsole.block.CanvasBlock;
import dev.crtconsole.block.CanvasPixelBlock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A Game Boy's picture as a wall of blocks in the sky, one block for each pixel. The lightest shade
 * stays empty, so the sky is the background. The two darker shades are two blocks thick and stand
 * out towards the player, which gives the picture depth.
 *
 * <p>The blocks are put only into the client's copy of the world: the server and its saved world
 * never see them. They replace nothing but air, so a mountain in the way hides a part of the picture.
 *
 * <p>Belongs to the client's main thread.
 */
final class BlockCanvas {
	static final int WIDTH = 160, HEIGHT = 144;
	/** How far behind the console the wall floats: the whole of it fits into the view from there. */
	static final int DISTANCE = 112;
	/** How far above the console the lowest row is, to clear trees and small hills. */
	private static final int RAISE = 8;
	/** How many blocks thick each shade is. More would hide the gaps in small letters, seen from below. */
	private static final int[] THICKNESS = {0, 1, 2, 2};
	private static final int DEPTH = 2;
	private static final byte UNKNOWN = -1;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE;

	private final ClientLevel level;
	private final BlockPos topLeft;
	private final Direction right;
	private final Direction front;
	private final byte[] wanted = new byte[WIDTH * HEIGHT];
	private final byte[] shown = new byte[WIDTH * HEIGHT];
	private final BlockState[] states = new BlockState[4];

	/** A wall for the console at a place, which looks to the given side. */
	BlockCanvas(ClientLevel level, BlockPos console, Direction facing) {
		this.level = level;
		this.front = facing;
		this.right = facing.getCounterClockWise(); // right as seen by a player who looks at the front
		this.topLeft = console.relative(facing.getOpposite(), DISTANCE).relative(right, -WIDTH / 2).above(RAISE + HEIGHT - 1);
		states[0] = Blocks.AIR.defaultBlockState();
		for (int shade = 1; shade < states.length; shade++) {
			states[shade] = CrtConsole.CANVAS_PIXEL.defaultBlockState().setValue(CanvasPixelBlock.SHADE, shade)
				.setValue(CanvasPixelBlock.AXIS, facing.getAxis());
		}
	}

	/** Whether the wall fits below the upper end of the world for a console at this height. */
	static boolean fits(ClientLevel level, BlockPos console) {
		return console.getY() + RAISE + HEIGHT - 1 <= level.getMaxY();
	}

	Vec3 center() {
		return Vec3.atCenterOf(topLeft.relative(right, WIDTH / 2).below(HEIGHT / 2));
	}

	/** Where a line of sight meets the picture, its empty parts included; null if it misses. */
	@Nullable Vec3 hit(Vec3 eye, Vec3 look) {
		Vec3 toCenter = center().subtract(eye);
		Vec3 normal = Vec3.atLowerCornerOf(front.getUnitVec3i());
		double towards = look.dot(normal);
		double distance = Math.abs(towards) < 1.0E-6 ? -1 : toCenter.dot(normal) / towards;
		if (distance <= 0) {
			return null;
		}
		Vec3 offset = look.scale(distance).subtract(toCenter);
		boolean inside = Math.abs(offset.dot(Vec3.atLowerCornerOf(right.getUnitVec3i()))) <= WIDTH / 2.0 && Math.abs(offset.y) <= HEIGHT / 2.0;
		return inside ? eye.add(look.scale(distance)) : null;
	}

	/** Takes a new picture, pixels as ABGR. It appears with the next {@link #draw}. */
	void setPicture(int[] abgr, int width, int height) {
		if (width != WIDTH || height != HEIGHT) {
			return;
		}
		for (int i = 0; i < wanted.length; i++) {
			wanted[i] = (byte) shade(abgr[i]);
		}
	}

	/** Changes the blocks that differ from the picture. Pixels in chunks that are not loaded wait. */
	void draw() {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x < WIDTH; x++) {
			int blockX = topLeft.getX() + right.getStepX() * x, blockZ = topLeft.getZ() + right.getStepZ() * x;
			int frontX = blockX + front.getStepX() * (DEPTH - 1), frontZ = blockZ + front.getStepZ() * (DEPTH - 1);
			if (!level.hasChunk(blockX >> 4, blockZ >> 4) || !level.hasChunk(frontX >> 4, frontZ >> 4)) {
				continue;
			}
			for (int y = 0, i = x; y < HEIGHT; y++, i += WIDTH) {
				if (shown[i] != wanted[i]) {
					int layers = shown[i] == UNKNOWN ? DEPTH : Math.max(THICKNESS[shown[i]], THICKNESS[wanted[i]]);
					for (int layer = 0; layer < layers; layer++) {
						pos.set(blockX + front.getStepX() * layer, topLeft.getY() - y, blockZ + front.getStepZ() * layer);
						BlockState there = level.getBlockState(pos);
						if (there.isAir() || there.is(CrtConsole.CANVAS_PIXEL)) {
							level.setBlock(pos, layer < THICKNESS[wanted[i]] ? states[wanted[i]] : states[0], FLAGS);
						}
					}
					shown[i] = wanted[i];
				}
			}
		}
	}

	/** Takes the wall down. */
	void erase() {
		java.util.Arrays.fill(wanted, (byte) 0);
		draw();
	}

	/** A chunk came fresh from the server, without our blocks. */
	void chunkLoaded(int chunkX, int chunkZ) {
		for (int x = 0; x < WIDTH; x++) {
			for (int layer = 0; layer < DEPTH; layer++) {
				BlockPos column = topLeft.relative(right, x).relative(front, layer);
				if (column.getX() >> 4 == chunkX && column.getZ() >> 4 == chunkZ) {
					for (int i = x; i < shown.length; i += WIDTH) {
						shown[i] = UNKNOWN;
					}
				}
			}
		}
	}

	/** The Game Boy's four shades from 0 (lightest) to 3; colours of a Game Boy Color by their brightness. */
	static int shade(int abgr) {
		int r = abgr & 0xFF, g = abgr >> 8 & 0xFF, b = abgr >> 16 & 0xFF;
		int brightness = (r * 77 + g * 151 + b * 28) >> 8;
		return 3 - Math.min(3, (brightness + 42) / 85);
	}
}
