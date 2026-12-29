package dev.crtconsole.client.mixin.pc;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.audio.Library;
import dev.crtconsole.client.pc.PcGuest;
import dev.crtconsole.client.pc.PcGuestSound;
import java.nio.IntBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guest: the sound is mixed for the host instead of the loudspeakers. */
@Mixin(Library.class)
abstract class LibraryMixin {
	@Inject(method = "openDeviceOrFallback", at = @At("HEAD"), cancellable = true)
	private static void crtconsole$open(String preferred, String fallback, CallbackInfoReturnable<Long> info) {
		if (PcGuest.isActive()) {
			info.setReturnValue(PcGuestSound.openDevice());
		}
	}

	@WrapOperation(method = "init", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/ALC10;alcCreateContext(JLjava/nio/IntBuffer;)J"))
	private long crtconsole$context(long device, IntBuffer attributes, Operation<Long> original) {
		if (!PcGuest.isActive()) {
			return original.call(device, attributes);
		}
		long context = original.call(device, PcGuestSound.contextAttributes());
		PcGuestSound.start(device);
		return context;
	}

	@Inject(method = "cleanup", at = @At("HEAD"))
	private void crtconsole$close(CallbackInfo info) {
		if (PcGuest.isActive()) {
			PcGuestSound.stop();
		}
	}
}
