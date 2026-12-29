package dev.crtconsole.client.pc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import java.util.BitSet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec2;

/**
 * The player sits at the PC: its picture is on the monitor in the world, which the player sees as
 * before, or fills the window after F10. Keyboard and mouse go to the second
 * Minecraft, straight from where this one gets them and before it acts on any of them. Only F10
 * and F12 stay here; F12 gets the player up, and the PC stays on. With Shift they go on to the second
 * Minecraft, for a PC in there.
 */
public class PcScreen extends Screen {
	// Not F11: macOS keeps it for itself, to show the desktop.
	private static final int EXIT_KEY = InputConstants.KEY_F12, SIZE_KEY = InputConstants.KEY_F10;
	private static final int HINT_TICKS = 100;
	private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFA0A0A0;

	private final PcManager pc;
	private final BitSet heldKeys = new BitSet();
	private final BitSet heldButtons = new BitSet();
	private int pictureX, pictureY, pictureWidth = 1, pictureHeight = 1;
	private boolean mouseGrabbed;
	private boolean textInput;
	private boolean hudHidden;
	private int age;
	private int pictureAge;

	PcScreen(PcManager pc) {
		super(Component.translatable("crtconsole.pc.title"));
		this.pc = pc;
	}

	// Input, from the mixins.

	public void key(int action, KeyEvent event) {
		if (event.key() == EXIT_KEY || event.key() == SIZE_KEY) {
			if (action == 1 && (heldKeys.get(InputConstants.KEY_LSHIFT) || heldKeys.get(InputConstants.KEY_RSHIFT))) {
				// Without Shift, which would send it on one game further.
				releaseAll();
				pc.send(new PcLink.Event(PcLink.Event.KEY, 1, event.key(), event.keycode(), 0, 0, 0, 0, 0));
				pc.send(new PcLink.Event(PcLink.Event.KEY, 0, event.key(), event.keycode(), 0, 0, 0, 0, 0));
			} else if (action == 1 && pc.isReturning() && event.key() == EXIT_KEY) {
				pc.stayHere();
				onClose();
			} else if (action == 1 && pc.isTravelling()) {
				pictureAge = age; // There is no body to get up with: show the hint again.
			} else if (action == 1 && event.key() == SIZE_KEY) {
				pc.toggleLarge();
				pictureAge = age;
			} else if (action == 1) {
				onClose();
			}
			return;
		}
		heldKeys.set(event.key(), action != 0);
		pc.send(new PcLink.Event(PcLink.Event.KEY, action, event.key(), event.keycode(), event.modifiers(), 0, 0, 0, 0));
	}

	public void character(int codePoint) {
		pc.send(new PcLink.Event(PcLink.Event.CHARACTER, codePoint, 0, 0, 0, 0, 0, 0, 0));
	}

	public void move(double windowX, double windowY, double dx, double dy) {
		Window window = minecraft.getWindow();
		PcMonitor monitor = pc.monitorInUse();
		if (monitor != null) {
			Vec2 place = monitor.pictureAt(minecraft.gameRenderer.mainCamera(), window, windowX, windowY);
			sendMove(place.x, place.y, dx, dy);
			return;
		}
		double x = windowX * window.getGuiScaledWidth() / window.getScreenWidth();
		double y = windowY * window.getGuiScaledHeight() / window.getScreenHeight();
		sendMove((x - pictureX) / pictureWidth, (y - pictureY) / pictureHeight, dx, dy);
	}

	private void sendMove(double x, double y, double dx, double dy) {
		pc.send(new PcLink.Event(PcLink.Event.MOVE, 0, 0, 0, 0, Math.clamp(x, 0, 1) * PcLink.WIDTH, Math.clamp(y, 0, 1) * PcLink.HEIGHT, dx, dy));
	}

	public void button(MouseButtonInfo button, int action) {
		heldButtons.set(button.button(), action != 0);
		pc.send(new PcLink.Event(PcLink.Event.BUTTON, action, button.button(), 0, button.modifiers(), 0, 0, 0, 0));
	}

	public void scroll(double dx, double dy) {
		pc.send(new PcLink.Event(PcLink.Event.SCROLL, 0, 0, 0, 0, 0, 0, dx, dy));
	}

	@Override
	public void tick() {
		age++;
		if (!pc.isOn()) {
			onClose();
		}
	}

	@Override
	public void removed() {
		releaseAll();
		grabMouse(false);
		hideHud(false);
	}

	/** Lets go of everything, or the figure in the second game runs on. */
	private void releaseAll() {
		heldKeys.stream().forEach(key -> pc.send(new PcLink.Event(PcLink.Event.KEY, 0, key, 0, 0, 0, 0, 0, 0)));
		heldButtons.stream().forEach(button -> pc.send(new PcLink.Event(PcLink.Event.BUTTON, 0, button, 0, 0, 0, 0, 0, 0)));
		heldKeys.clear();
		heldButtons.clear();
	}

	@Override
	public boolean isPauseScreen() {
		return pc.isTravelling(); // The body left behind is safe while its world stands still.
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		if (pc.monitorInUse() == null) {
			graphics.fill(0, 0, width, height, 0xFF000000);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		grabMouse(pc.wantsMouseGrabbed());
		if (textInput != pc.wantsText()) {
			textInput = !textInput;
			minecraft.onTextInputFocusChange(this, textInput);
		}
		PcMonitor monitor = pc.monitorInUse();
		hideHud(monitor != null);
		Identifier picture = pc.screenTexture();
		if (picture == null) {
			graphics.centeredText(font, Component.translatable("crtconsole.pc.starting", age / 20), width / 2, height / 2 - 10, WHITE);
			graphics.centeredText(font, Component.translatable(pc.isReturning() ? "crtconsole.rift.returning" : "crtconsole.pc.hint"), width / 2, height / 2 + 6, GRAY);
			pictureAge = age;
			return;
		}
		if (monitor == null) {
			drawLarge(graphics, picture);
		}
		if (age - pictureAge < HINT_TICKS) {
			Component hint = Component.translatable(pc.isTravelling() ? "crtconsole.rift.hint" : "crtconsole.pc.hint");
			graphics.fill(3, 3, 9 + font.width(hint), 9 + font.lineHeight, 0x90000000);
			graphics.text(font, hint, 6, 6, WHITE, false);
		}
	}

	private void drawLarge(GuiGraphicsExtractor graphics, Identifier picture) {
		pictureHeight = Math.min(height, width * PcLink.HEIGHT / PcLink.WIDTH);
		pictureWidth = pictureHeight * PcLink.WIDTH / PcLink.HEIGHT;
		pictureX = (width - pictureWidth) / 2;
		pictureY = (height - pictureHeight) / 2;
		graphics.blit(picture, pictureX, pictureY, pictureX + pictureWidth, pictureY + pictureHeight, 0, 1, 0, 1);
	}

	/** Hand and hotbar would cover the monitor. */
	private void hideHud(boolean hide) {
		if (hide != hudHidden && (hudHidden || !minecraft.gui.hud.isHidden())) {
			minecraft.gui.hud.toggle();
			hudHidden = hide;
		}
	}

	/** Follows the second game: a hidden pointer that only moves while it turns the view, the usual one in its menus. */
	private void grabMouse(boolean grab) {
		if (grab == mouseGrabbed) {
			return;
		}
		mouseGrabbed = grab;
		Window window = minecraft.getWindow();
		double x = window.getScreenWidth() / 2.0, y = window.getScreenHeight() / 2.0;
		if (grab) {
			InputConstants.grabMouse(window, x, y);
		} else {
			InputConstants.releaseMouse(window, x, y);
		}
	}
}
