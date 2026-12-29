package dev.crtconsole.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.crtconsole.client.ConsoleManager;
import dev.crtconsole.client.emu.ConsoleSystem;
import dev.crtconsole.client.emu.RomLibrary;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * The player picks the game to put into the console: a list of the games folder that narrows as
 * the player types. Enter or a double click switches the console on.
 */
public class RomSelectScreen extends Screen {
	private static final int ROW_HEIGHT = 12;
	private static final int LIST_TOP = 48;
	private static final int WHITE = 0xFFFFFFFF, GRAY = 0xFFA0A0A0, RED = 0xFFFF6060, YELLOW = 0xFFFFFF80;

	private final ConsoleManager consoles;
	private final BlockPos pos;
	private final ConsoleSystem system;
	private final RomLibrary library;
	private List<RomLibrary.Entry> all = List.of();
	private List<RomLibrary.Entry> shown = List.of();
	private String filter = "";
	private int selected;
	private int scroll;
	private String problem = "";

	public RomSelectScreen(ConsoleManager consoles, BlockPos pos, ConsoleSystem system) {
		super(Component.translatable("crtconsole.select.title", system.name()));
		this.consoles = consoles;
		this.pos = pos;
		this.system = system;
		this.library = consoles.library(system);
		try {
			all = library.list();
		} catch (IOException e) {
			problem = "Cannot read " + library.folder() + ": " + e.getMessage();
		}
		applyFilter();
	}

	@Override
	protected void init() {
		// Without this the window delivers key presses but no typed characters: Minecraft asks for
		// text only while something wants it, and this screen has no text field that would ask.
		// Minecraft ends it by itself when the screen goes away.
		minecraft.onTextInputFocusChange(this, true);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int page = Math.max(1, visibleRows() - 1);
		switch (event.key()) {
			case InputConstants.KEY_ESCAPE -> onClose();
			case InputConstants.KEY_UP -> select(selected - 1);
			case InputConstants.KEY_DOWN -> select(selected + 1);
			case InputConstants.KEY_PAGEUP -> select(selected - page);
			case InputConstants.KEY_PAGEDOWN -> select(selected + page);
			case InputConstants.KEY_HOME -> select(0);
			case InputConstants.KEY_END -> select(shown.size() - 1);
			case InputConstants.KEY_RETURN -> start();
			case InputConstants.KEY_BACKSPACE -> {
				if (!filter.isEmpty()) {
					filter = filter.substring(0, filter.offsetByCodePoints(filter.length(), -1));
					applyFilter();
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (event.isAllowedChatCharacter() && filter.length() < 60) {
			filter += event.codepointAsString();
			applyFilter();
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll = clampScroll(scroll - (int) Math.signum(scrollY) * 3);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int row = (int) Math.floor((event.y() - LIST_TOP) / ROW_HEIGHT);
		if (event.isLeftMouse() && row >= 0 && row < visibleRows() && scroll + row < shown.size()) {
			selected = scroll + row;
			if (doubleClick) {
				start();
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		int left = Math.max(16, width / 2 - 180), right = width - left;
		graphics.centeredText(font, title, width / 2, 12, WHITE);
		graphics.text(font, Component.translatable("crtconsole.select.search", filter + "_"), left, 30, YELLOW, false);
		String count = shown.size() + " / " + all.size();
		graphics.text(font, count, right - font.width(count), 30, GRAY, false);

		int rows = visibleRows();
		graphics.fill(left - 4, LIST_TOP - 3, right + 4, LIST_TOP + rows * ROW_HEIGHT + 1, 0xA0000000);
		for (int row = 0; row < rows && scroll + row < shown.size(); row++) {
			int index = scroll + row, y = LIST_TOP + row * ROW_HEIGHT;
			if (index == selected) {
				graphics.fill(left - 2, y - 2, right + 2, y + ROW_HEIGHT - 2, 0xFF3A5FCD);
			}
			String title = font.plainSubstrByWidth(shown.get(index).title(), right - left);
			graphics.text(font, title, left, y, WHITE, false);
		}

		int footer = LIST_TOP + rows * ROW_HEIGHT + 6;
		if (!problem.isEmpty()) {
			graphics.textWithWordWrap(font, Component.literal(problem), left, footer, right - left, RED);
		} else if (all.isEmpty()) {
			graphics.textWithWordWrap(font, Component.translatable("crtconsole.select.empty", system.name(), library.folder().toString()), left, footer, right - left, YELLOW);
		} else {
			graphics.text(font, Component.translatable("crtconsole.select.hint"), left, footer, GRAY, false);
		}
	}

	private void start() {
		if (selected < 0 || selected >= shown.size()) {
			return;
		}
		try {
			consoles.start(pos, system, shown.get(selected));
			minecraft.gui.setScreen(new PlayScreen(consoles, system));
		} catch (IOException e) {
			problem = e.getMessage();
		}
	}

	private void applyFilter() {
		String[] words = filter.toLowerCase(Locale.ROOT).trim().split("\\s+");
		shown = all.stream().filter(entry -> {
			String title = entry.title().toLowerCase(Locale.ROOT);
			for (String word : words) {
				if (!title.contains(word)) {
					return false;
				}
			}
			return true;
		}).toList();
		selected = 0;
		scroll = 0;
	}

	private void select(int index) {
		if (shown.isEmpty()) {
			return;
		}
		selected = Math.clamp(index, 0, shown.size() - 1);
		int rows = visibleRows();
		if (selected < scroll) {
			scroll = selected;
		} else if (selected >= scroll + rows) {
			scroll = selected - rows + 1;
		}
	}

	private int visibleRows() {
		return Math.max(1, (height - LIST_TOP - 40) / ROW_HEIGHT);
	}

	private int clampScroll(int value) {
		return Math.clamp(value, 0, Math.max(0, shown.size() - visibleRows()));
	}
}
