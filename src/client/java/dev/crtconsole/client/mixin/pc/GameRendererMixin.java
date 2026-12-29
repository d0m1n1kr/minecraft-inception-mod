package dev.crtconsole.client.mixin.pc;

import dev.crtconsole.client.pc.PcManager;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Host: a world that is covered by the picture of the second game is not drawn. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@ModifyVariable(method = "extract", at = @At("HEAD"), argsOnly = true)
	private boolean crtconsole$skipHiddenWorld(boolean drawWorld) {
		return drawWorld && !PcManager.get().coversWindow();
	}
}
