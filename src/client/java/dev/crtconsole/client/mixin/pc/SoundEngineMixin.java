package dev.crtconsole.client.mixin.pc;

import dev.crtconsole.client.pc.PcGuest;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Guest: headphones that come and go are the host's business. */
@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
	@Inject(method = "shouldChangeDevice", at = @At("HEAD"), cancellable = true)
	private void crtconsole$keepDevice(CallbackInfoReturnable<Boolean> info) {
		if (PcGuest.isActive()) {
			info.setReturnValue(false);
		}
	}
}
