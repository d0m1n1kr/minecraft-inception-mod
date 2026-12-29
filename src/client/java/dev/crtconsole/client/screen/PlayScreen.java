package dev.crtconsole.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.client.ConsoleManager;
import dev.crtconsole.client.emu.ConsoleSystem;
import dev.crtconsole.client.emu.EmulatorSession;
import dev.crtconsole.libretro.LibretroCore;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The player holds the joypad: while this screen is open the keyboard plays the game instead of
 * moving the player. The picture stays on the television in the world; Tab brings it up large.
 * Closing the screen puts the joypad down, the console stays on.
 *
 * <p>Keys are matched by their position on the keyboard, not by the letter printed on them, so the
 * layout is the same on every keyboard. The keys I J K L lie like the four buttons on the right of
 * a joypad. A console with an analog stick takes W A S D for the stick and the arrow keys for its
 * second group of direction buttons. A console with a touch screen takes the mouse as the pen,
 * on the large picture.
 *
 * <p>F2 and F11 are not used here: Minecraft takes them for screenshots and full screen before a
 * screen sees them.
 */
public class PlayScreen extends Screen {
	private static final int HINT_TICKS = 200;
	private static final int MESSAGE_TICKS = 50;
	private static final int WHITE = 0xFFFFFFFF;
	// Bits in stickKeys.
	private static final int LEFT_UP = 0, LEFT_DOWN = 1, LEFT_LEFT = 2, LEFT_RIGHT = 3, RIGHT_UP = 4, RIGHT_DOWN = 5, RIGHT_LEFT = 6, RIGHT_RIGHT = 7;

	private final ConsoleManager consoles;
	private final ConsoleSystem system;
	private final List<Component> hints = new ArrayList<>();
	private int heldButtons;
	private int stickKeys;
	private boolean penDown;
	private boolean large;
	private boolean hudHiddenHere;
	private int pictureX, pictureY, pictureWidth, pictureHeight;
	private int age;
	private String message = "";
	private int messageUntil;

	public PlayScreen(ConsoleManager consoles, ConsoleSystem system) {
		super(Component.translatable("crtconsole.play.title"));
		this.consoles = consoles;
		this.system = system;
		// The pen needs the large picture.
		this.large = system.touchScreen();
		boolean stick = system.controls() == ConsoleSystem.Controls.STICK;
		hints.add(Component.translatable("crtconsole.play.hint.leave"));
		hints.add(Component.translatable(stick ? "crtconsole.play.hint.move.stick" : "crtconsole.play.hint.move.pad"));
		hints.add(Component.translatable("crtconsole.play.hint.buttons." + system.type().id()));
		if (system.touchScreen()) {
			hints.add(Component.translatable("crtconsole.play.hint.touch"));
		}
		hints.add(Component.translatable("crtconsole.play.hint.console"));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		EmulatorSession session = consoles.session();
		if (session == null) {
			onClose();
			return true;
		}
		switch (event.key()) {
			case InputConstants.KEY_ESCAPE -> onClose();
			case InputConstants.KEY_TAB -> large = !large;
			case InputConstants.KEY_F5 -> session.saveState();
			case InputConstants.KEY_F8 -> session.loadState();
			case InputConstants.KEY_F9 -> session.reset();
			case InputConstants.KEY_F10 -> {
				consoles.stop();
				onClose();
			}
			default -> hold(event.key(), true);
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		hold(event.key(), false);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse()) {
			penDown = touch(event.x(), event.y(), true);
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (penDown) {
			touch(event.x(), event.y(), true);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (penDown) {
			penDown = false;
			touch(event.x(), event.y(), false);
		}
		return true;
	}

	@Override
	public void tick() {
		age++;
		EmulatorSession session = consoles.session();
		if (session == null) {
			onClose();
			return;
		}
		String notice = session.takeNotice();
		if (notice != null) {
			message = notice;
			messageUntil = age + MESSAGE_TICKS;
		}
	}

	@Override
	public void added() {
		// Hand and hotbar would cover a part of the huge picture.
		if (consoles.hasCanvas() && !minecraft.gui.hud.isHidden()) {
			minecraft.gui.hud.toggle();
			hudHiddenHere = true;
		}
	}

	@Override
	public void removed() {
		if (hudHiddenHere && minecraft.gui.hud.isHidden()) {
			minecraft.gui.hud.toggle();
		}
		hudHiddenHere = false;
		heldButtons = 0;
		stickKeys = 0;
		penDown = false;
		EmulatorSession session = consoles.session();
		if (session != null) {
			session.setJoypad(0);
			session.setSticks(0, 0, 0, 0);
			session.setPointer(0, 0, false);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		// Nothing: the player keeps looking at the television.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		EmulatorSession session = consoles.session();
		Identifier picture = consoles.screenTexture();
		pictureWidth = 0;
		if (large && session != null && picture != null) {
			graphics.fill(0, 0, width, height, 0xFF000000);
			pictureHeight = Math.min(height, Math.round(width / session.aspectRatio()));
			pictureWidth = Math.round(pictureHeight * session.aspectRatio());
			pictureX = (width - pictureWidth) / 2;
			pictureY = (height - pictureHeight) / 2;
			graphics.blit(picture, pictureX, pictureY, pictureX + pictureWidth, pictureY + pictureHeight, 0, 1, 0, 1);
		}
		int y = 6;
		if (age < HINT_TICKS) {
			int widest = 0;
			for (Component hint : hints) {
				widest = Math.max(widest, font.width(hint));
			}
			graphics.fill(3, 3, 9 + widest, 7 + hints.size() * (font.lineHeight + 1), 0x90000000);
			for (Component hint : hints) {
				graphics.text(font, hint, 6, y, WHITE, false);
				y += font.lineHeight + 1;
			}
			y += 6;
		}
		if (age < messageUntil) {
			graphics.centeredText(font, message, width / 2, y, WHITE);
		}
	}

	/** Puts the pen on the touch screen at a place of this screen, or lifts it. Returns whether the console has a pen to put there. */
	private boolean touch(double mouseX, double mouseY, boolean down) {
		EmulatorSession session = consoles.session();
		if (!system.touchScreen() || session == null || pictureWidth == 0) {
			return false;
		}
		session.setPointer((float) ((mouseX - pictureX) / pictureWidth), (float) ((mouseY - pictureY) / pictureHeight), down);
		return true;
	}

	private void hold(int key, boolean down) {
		int button = button(key);
		if (button >= 0) {
			heldButtons = down ? heldButtons | 1 << button : heldButtons & ~(1 << button);
		}
		int direction = stickDirection(key);
		if (direction >= 0) {
			stickKeys = down ? stickKeys | 1 << direction : stickKeys & ~(1 << direction);
		}
		EmulatorSession session = consoles.session();
		if (session != null) {
			session.setJoypad(heldButtons);
			session.setSticks(axis(LEFT_LEFT, LEFT_RIGHT), axis(LEFT_UP, LEFT_DOWN), axis(RIGHT_LEFT, RIGHT_RIGHT), axis(RIGHT_UP, RIGHT_DOWN));
		}
	}

	private float axis(int negative, int positive) {
		return ((stickKeys >> positive) & 1) - ((stickKeys >> negative) & 1);
	}

	/** The direction of a stick a key stands for, or -1; only for consoles with sticks. */
	private int stickDirection(int key) {
		if (system.controls() != ConsoleSystem.Controls.STICK) {
			return -1;
		}
		return switch (key) {
			case InputConstants.KEY_W -> LEFT_UP;
			case InputConstants.KEY_S -> LEFT_DOWN;
			case InputConstants.KEY_A -> LEFT_LEFT;
			case InputConstants.KEY_D -> LEFT_RIGHT;
			case InputConstants.KEY_UP -> RIGHT_UP;
			case InputConstants.KEY_DOWN -> RIGHT_DOWN;
			case InputConstants.KEY_LEFT -> RIGHT_LEFT;
			case InputConstants.KEY_RIGHT -> RIGHT_RIGHT;
			default -> -1;
		};
	}

	/** The joypad button a key stands for, or -1. */
	private int button(int key) {
		if (system.controls() == ConsoleSystem.Controls.STICK) {
			switch (key) {
				case InputConstants.KEY_T:
					return LibretroCore.BUTTON_UP;
				case InputConstants.KEY_G:
					return LibretroCore.BUTTON_DOWN;
				case InputConstants.KEY_F:
					return LibretroCore.BUTTON_LEFT;
				case InputConstants.KEY_H:
					return LibretroCore.BUTTON_RIGHT;
				case InputConstants.KEY_SPACE:
					return LibretroCore.BUTTON_L2;
				default:
					if (stickDirection(key) >= 0) {
						return -1;
					}
			}
		}
		return switch (key) {
			case InputConstants.KEY_UP, InputConstants.KEY_W -> LibretroCore.BUTTON_UP;
			case InputConstants.KEY_DOWN, InputConstants.KEY_S -> LibretroCore.BUTTON_DOWN;
			case InputConstants.KEY_LEFT, InputConstants.KEY_A -> LibretroCore.BUTTON_LEFT;
			case InputConstants.KEY_RIGHT, InputConstants.KEY_D -> LibretroCore.BUTTON_RIGHT;
			case InputConstants.KEY_L -> LibretroCore.BUTTON_A;
			case InputConstants.KEY_K -> LibretroCore.BUTTON_B;
			case InputConstants.KEY_I -> LibretroCore.BUTTON_X;
			case InputConstants.KEY_J -> LibretroCore.BUTTON_Y;
			case InputConstants.KEY_Q, InputConstants.KEY_U -> LibretroCore.BUTTON_L;
			case InputConstants.KEY_E, InputConstants.KEY_O -> LibretroCore.BUTTON_R;
			case InputConstants.KEY_RETURN -> LibretroCore.BUTTON_START;
			case InputConstants.KEY_RSHIFT, InputConstants.KEY_SPACE -> LibretroCore.BUTTON_SELECT;
			default -> -1;
		};
	}
}
