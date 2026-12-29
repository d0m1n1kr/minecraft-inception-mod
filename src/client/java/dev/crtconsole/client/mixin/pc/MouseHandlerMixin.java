package dev.crtconsole.client.mixin.pc;

import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.client.pc.PcScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Host: the mouse of a player who sits at the PC goes to the second game. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
	@Inject(method = "onMove", at = @At("HEAD"), cancellable = true)
	private void crtconsole$move(long window, double x, double y, double dx, double dy, CallbackInfo info) {
		PcScreen screen = PcManager.get().inputScreen(window);
		if (screen != null) {
			Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
			screen.move(x, y, dx, dy);
			info.cancel();
		}
	}

	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void crtconsole$button(long window, MouseButtonInfo button, int action, CallbackInfo info) {
		PcScreen screen = PcManager.get().inputScreen(window);
		if (screen != null) {
			screen.button(button, action);
			info.cancel();
		}
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void crtconsole$scroll(long window, double dx, double dy, CallbackInfo info) {
		PcScreen screen = PcManager.get().inputScreen(window);
		if (screen != null) {
			screen.scroll(dx, dy);
			info.cancel();
		}
	}
}
