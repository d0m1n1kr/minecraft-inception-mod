package dev.crtconsole.client.pc;

import com.mojang.blaze3d.platform.Window;
import dev.crtconsole.block.PcBlock;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The glass of a PC's monitor as it stands in the world, as in models/block/pc.json.
 *
 * @param front where the monitor looks to
 * @param right the right edge's direction, for someone who looks at the monitor
 */
record PcMonitor(Vec3 center, Vec3 front, Vec3 right) {
	private static final double WIDTH = 10 / 16.0, HEIGHT = 7.5 / 16.0;

	static PcMonitor of(BlockPos pos, BlockState state) {
		Direction facing = state.getValue(PcBlock.FACING);
		Vec3 front = Vec3.atLowerCornerOf(facing.getUnitVec3i());
		Vec3 right = Vec3.atLowerCornerOf(facing.getCounterClockWise().getUnitVec3i());
		Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 7.25 / 16, pos.getZ() + 0.5).add(front.scale(3 / 16.0)).add(right.scale(-2 / 16.0));
		return new PcMonitor(center, front, right);
	}

	/** Whether the glass is on the side of the monitor that one sees from there. */
	boolean isSeenFrom(Vec3 eye) {
		return eye.subtract(center).dot(front) > 0;
	}

	/** Which place of the picture is seen at a place of the window; both from 0 to 1, from the top left, and beyond next to the glass. */
	Vec2 pictureAt(Camera camera, Window window, double windowX, double windowY) {
		double slope = Math.tan(Math.toRadians(camera.getFov()) / 2);
		double up = (1 - 2 * windowY / window.getScreenHeight()) * slope;
		double left = (1 - 2 * windowX / window.getScreenWidth()) * slope * window.getScreenWidth() / window.getScreenHeight();
		Vec3 ray = new Vec3(camera.forwardVector()).add(new Vec3(camera.upVector()).scale(up)).add(new Vec3(camera.leftVector()).scale(left));
		if (ray.dot(front) > -1.0E-3) {
			return new Vec2(0.5F, 0.5F); // Points past the monitor for good.
		}
		Vec3 toCenter = center.subtract(camera.position());
		Vec3 offset = ray.scale(toCenter.dot(front) / ray.dot(front)).subtract(toCenter);
		return new Vec2((float) (0.5 + offset.dot(right) / WIDTH), (float) (0.5 - offset.y / HEIGHT));
	}
}
