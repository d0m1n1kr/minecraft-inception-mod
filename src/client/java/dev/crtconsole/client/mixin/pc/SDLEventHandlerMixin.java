package dev.crtconsole.client.mixin.pc;

import com.mojang.blaze3d.platform.SDLEventHandler;
import dev.crtconsole.client.pc.PcGuest;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Guest: the host's events come after those of the window system. */
@Mixin(SDLEventHandler.class)
abstract class SDLEventHandlerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "pollEvents", at = @At("TAIL"))
	private void crtconsole$poll(CallbackInfo info) {
		if (PcGuest.isActive() && minecraft.keyboardHandler != null && minecraft.mouseHandler != null) {
			PcGuest.pollInput(minecraft, ((TextInputManagerAccessor) minecraft.textInputManager()).crtconsole$isTextInputEnabled());
		}
	}
}
