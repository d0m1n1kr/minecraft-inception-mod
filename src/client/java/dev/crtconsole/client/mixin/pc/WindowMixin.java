package dev.crtconsole.client.mixin.pc;

import com.mojang.blaze3d.platform.Window;
import dev.crtconsole.client.pc.PcGuest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guest: the window never shows up, always has the focus and has one pixel for each point. */
@Mixin(Window.class)
abstract class WindowMixin {
	@Inject(method = "show", at = @At("HEAD"), cancellable = true)
	private void crtconsole$stayHidden(CallbackInfo info) {
		if (PcGuest.isActive()) {
			info.cancel();
		}
	}

	@Inject(method = "isFocused", at = @At("HEAD"), cancellable = true)
	private void crtconsole$focused(CallbackInfoReturnable<Boolean> info) {
		if (PcGuest.isActive()) {
			info.setReturnValue(true);
		}
	}

	@Inject(method = "queryFramebufferSize", at = @At("HEAD"), cancellable = true)
	private void crtconsole$size(CallbackInfoReturnable<Window.FramebufferSize> info) {
		if (PcGuest.isActive()) {
			info.setReturnValue(PcGuest.framebufferSize());
		}
	}

	/** The system reports the size in the finer pixels of its display as well. */
	@Inject(method = "onFramebufferResize", at = @At("HEAD"), cancellable = true)
	private void crtconsole$keepSize(int width, int height, CallbackInfo info) {
		if (PcGuest.isActive()) {
			info.cancel();
		}
	}
}
