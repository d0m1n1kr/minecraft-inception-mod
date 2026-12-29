package dev.crtconsole.client.mixin.pc;

import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.client.pc.PcScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Host: the keyboard of a player who sits at the PC goes to the second game. */
@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void crtconsole$key(long window, int action, KeyEvent event, CallbackInfo info) {
		PcScreen screen = PcManager.get().inputScreen(window);
		if (screen != null) {
			Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
			screen.key(action, event);
			info.cancel();
		}
	}

	@Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
	private void crtconsole$character(long window, CharacterEvent event, CallbackInfo info) {
		PcScreen screen = PcManager.get().inputScreen(window);
		if (screen != null) {
			screen.character(event.codepoint());
			info.cancel();
		}
	}
}
