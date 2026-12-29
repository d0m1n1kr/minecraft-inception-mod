package dev.crtconsole.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.crtconsole.block.CrtTvBlock;
import dev.crtconsole.block.CrtTvBlockEntity;
import dev.crtconsole.block.PcBlock;
import dev.crtconsole.client.pc.PcManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Draws the picture on the glass of a television or a PC's monitor. One that is off shows only its model. */
public class CrtTvRenderer implements BlockEntityRenderer<CrtTvBlockEntity, CrtTvRenderer.State> {
	/** Where the glass is in the model of a block that faces north, in blocks. */
	private record Glass(float left, float right, float top, float bottom, float z) {
	}

	public static class State extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		@Nullable Identifier picture;
		float aspectRatio;
		Glass glass = TELEVISION;
	}

	private static final Glass TELEVISION = new Glass(14 / 16F, 4 / 16F, 15 / 16F, 7.5F / 16F, 3 / 16F - 0.002F);
	private static final Glass PC = new Glass(15 / 16F, 5 / 16F, 11 / 16F, 3.5F / 16F, 5 / 16F - 0.002F);

	public CrtTvRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CrtTvBlockEntity blockEntity, State state, float partialTicks, Vec3 cameraPosition,
			ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTicks, cameraPosition, breakProgress);
		state.facing = blockEntity.getBlockState().getValue(CrtTvBlock.FACING);
		if (blockEntity.getBlockState().getBlock() instanceof PcBlock) {
			state.glass = PC;
			state.picture = PcManager.get().screenTexture(blockEntity.getBlockPos());
			state.aspectRatio = 4 / 3F;
			return;
		}
		ConsoleManager consoles = ConsoleManager.get();
		state.glass = TELEVISION;
		state.picture = consoles.screenTexture(blockEntity.getBlockPos());
		state.aspectRatio = consoles.session() != null ? consoles.session().aspectRatio() : 4 / 3F;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		Identifier picture = state.picture;
		if (picture == null) {
			return;
		}
		// Fit the picture into the glass without stretching it.
		float glassWidth = state.glass.left() - state.glass.right(), glassHeight = state.glass.top() - state.glass.bottom();
		float width = Math.min(glassWidth, glassHeight * state.aspectRatio);
		float height = width / state.aspectRatio;
		float centerX = (state.glass.left() + state.glass.right()) / 2, centerY = (state.glass.top() + state.glass.bottom()) / 2;
		// Seen from the front of a north-facing television, east (+x) is on the viewer's left.
		float left = centerX + width / 2, right = centerX - width / 2;
		float top = centerY + height / 2, bottom = centerY - height / 2;
		float z = state.glass.z();
		int light = LightCoordsUtil.FULL_BRIGHT;

		poseStack.pushPose();
		poseStack.translate(0.5F, 0, 0.5F);
		poseStack.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
		poseStack.translate(-0.5F, 0, -0.5F);
		collector.submitCustomGeometry(poseStack, RenderTypes.text(picture), (pose, buffer) -> {
			buffer.addVertex(pose, left, top, z).setColor(-1).setUv(0, 0).setLight(light);
			buffer.addVertex(pose, left, bottom, z).setColor(-1).setUv(0, 1).setLight(light);
			buffer.addVertex(pose, right, bottom, z).setColor(-1).setUv(1, 1).setLight(light);
			buffer.addVertex(pose, right, top, z).setColor(-1).setUv(1, 0).setLight(light);
		});
		poseStack.popPose();
	}
}
