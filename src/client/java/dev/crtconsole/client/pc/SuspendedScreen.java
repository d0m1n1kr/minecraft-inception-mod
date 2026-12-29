package dev.crtconsole.client.pc;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Guest: the player has left through a rift. The world stands still until they come back or sit down at the PC. */
public class SuspendedScreen extends Screen {
	SuspendedScreen() {
		super(Component.translatable("crtconsole.rift.away"));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		graphics.centeredText(font, title, width / 2, height / 2 - 4, 0xFFFFFFFF);
	}
}
