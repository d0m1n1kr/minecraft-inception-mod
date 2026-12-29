package dev.crtconsole.client.mixin;

import dev.crtconsole.client.ConsoleManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets a click on the huge picture take the joypad up. The picture is too far away for Minecraft's own aiming. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void crtconsole$attack(CallbackInfoReturnable<Boolean> info) {
		if (ConsoleManager.get().clickCanvas()) {
			info.setReturnValue(false);
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void crtconsole$use(CallbackInfo info) {
		if (ConsoleManager.get().clickCanvas()) {
			info.cancel();
		}
	}
}
