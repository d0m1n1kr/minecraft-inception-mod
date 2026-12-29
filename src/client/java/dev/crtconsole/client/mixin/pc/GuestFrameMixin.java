package dev.crtconsole.client.mixin.pc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuSurface;
import dev.crtconsole.client.pc.PcGuest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

/** Guest: a finished frame goes to the host instead of the window. */
@Mixin(Minecraft.class)
abstract class GuestFrameMixin {
	@Shadow
	@Final
	public GameRenderer gameRenderer;

	/** The system may keep a hidden window waiting for its next picture for ever. */
	@WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;acquireNextTexture()V"))
	private void crtconsole$noWindowPicture(GpuSurface surface, Operation<Void> original) {
		if (!PcGuest.isActive()) {
			original.call(surface);
		}
	}

	@Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render()V", shift = At.Shift.AFTER))
	private void crtconsole$send(boolean advanceGameTime, CallbackInfo info) {
		if (PcGuest.isActive()) {
			PcGuest.sendPicture(gameRenderer.mainRenderTarget());
		}
	}
}
