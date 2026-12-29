package dev.crtconsole.client.mixin.pc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.crtconsole.client.pc.PcGuest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guest: asks the host's events for held keys and leaves the real pointer alone. */
@Mixin(InputConstants.class)
abstract class InputConstantsMixin {
	@Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
	private static void crtconsole$keyDown(int key, CallbackInfoReturnable<Boolean> info) {
		if (PcGuest.isActive()) {
			info.setReturnValue(PcGuest.isKeyDown(key));
		}
	}

	@Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true)
	private static void crtconsole$pointer(Window window, double x, double y, CallbackInfo info) {
		if (PcGuest.isActive()) {
			info.cancel();
		}
	}
}
