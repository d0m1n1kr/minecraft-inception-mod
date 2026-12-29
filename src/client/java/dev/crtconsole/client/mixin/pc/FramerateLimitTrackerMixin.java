package dev.crtconsole.client.mixin.pc;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.crtconsole.client.pc.PcGuest;
import dev.crtconsole.client.pc.PcManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leaves the computer's power to the game that is being played. */
@Mixin(FramerateLimitTracker.class)
abstract class FramerateLimitTrackerMixin {
	/** The second game sends 30 pictures a second; twice that keeps the way of the input short. */
	private static final int CRTCONSOLE_COVERED = 60;
	/** Enough to notice that the player is back. */
	private static final int CRTCONSOLE_SUSPENDED = 5;

	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void crtconsole$limit(CallbackInfoReturnable<Integer> info) {
		if (PcGuest.isSuspended()) {
			info.setReturnValue(CRTCONSOLE_SUSPENDED);
		} else if (PcManager.get().coversWindow()) {
			info.setReturnValue(Math.min(info.getReturnValue(), CRTCONSOLE_COVERED));
		}
	}
}
