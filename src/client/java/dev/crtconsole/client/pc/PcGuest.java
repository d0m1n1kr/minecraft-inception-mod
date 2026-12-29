package dev.crtconsole.client.pc;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import dev.crtconsole.CrtConsole;
import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

/**
 * This Minecraft when it runs inside a PC block of another one: its window stays hidden, its
 * pictures go to the host and its input comes from there. The mixins in mixin.pc call it.
 *
 * <p>Belongs to the render thread.
 */
public final class PcGuest {
	/** The system property that names the link's file and makes a Minecraft a guest. */
	static final String PROPERTY = "crtconsole.pc.link";
	/** The system property with the process id of the host. */
	static final String HOST_PROPERTY = "crtconsole.pc.host";

	/** The system property that counts the Minecrafts around this one. */
	static final String DEPTH_PROPERTY = "crtconsole.pc.depth";
	/** In the guest's game folder: the folder name of the world open last. */
	static final String WORLD_FILE = "crtconsole_world.txt";
	/** How many Minecrafts may run inside one another below the player's own. Each takes one or two gigabytes. */
	private static final int MAX_DEPTH = 2;

	private static final int DEPTH = Integer.getInteger(DEPTH_PROPERTY, 0);
	private static final boolean ACTIVE = System.getProperty(PROPERTY) != null;
	// MAP_READ | COPY_DST, as Minecraft's screenshots.
	private static final int BUFFER_USAGE = 9;

	private static PcLink link;
	private static final BitSet heldKeys = new BitSet();
	private static boolean copying;
	private static int travellersSeen;
	private static boolean wasAtPc;
	private static boolean hadWorld;

	private PcGuest() {
	}

	static PcLink link() {
		return link;
	}

	public static boolean isActive() {
		return ACTIVE;
	}

	static int depth() {
		return DEPTH;
	}

	static boolean mayStartAnother() {
		return DEPTH < MAX_DEPTH;
	}

	public static Window.FramebufferSize framebufferSize() {
		return new Window.FramebufferSize(PcLink.WIDTH, PcLink.HEIGHT);
	}

	public static boolean isKeyDown(int key) {
		return key >= 0 && heldKeys.get(key);
	}

	/** Connects this Minecraft to its host, if it is a guest. As early as possible: starting up can take long. */
	public static void connect() {
		if (!ACTIVE) {
			return;
		}
		try {
			link = PcLink.open(Path.of(System.getProperty(PROPERTY)));
		} catch (IOException e) {
			throw new IllegalStateException("The PC's screen is not connected", e);
		}
		// Do not stay behind unseen when the host is gone, however it ended.
		long host = Long.getLong(HOST_PROPERTY, -1);
		ProcessHandle.of(host).ifPresentOrElse(handle -> handle.onExit().thenRun(PcGuest::hostIsGone), PcGuest::hostIsGone);
	}

	private static void hostIsGone() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft != null) {
			minecraft.execute(minecraft::stop);
		}
		Thread.ofPlatform().daemon().start(() -> {
			try {
				TimeUnit.SECONDS.sleep(30);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			Runtime.getRuntime().halt(1);
		});
	}

	/** Takes the input that came since the last frame, as if from the window system. */
	public static void pollInput(Minecraft minecraft, boolean textInput) {
		if (link.stopRequested()) {
			minecraft.stop();
		}
		long window = minecraft.getWindow().handle();
		for (PcLink.Event event; (event = link.poll()) != null; ) {
			switch (event.type()) {
				case PcLink.Event.KEY -> {
					heldKeys.set(event.b(), event.a() != 0);
					minecraft.keyboardHandler.keyPress(window, event.a(), new KeyEvent(event.b(), event.c(), event.d(), event.a() == -1));
				}
				case PcLink.Event.CHARACTER -> minecraft.keyboardHandler.charTyped(window, new CharacterEvent(event.a()));
				case PcLink.Event.MOVE -> minecraft.mouseHandler.onMove(window, event.x(), event.y(), event.dx(), event.dy());
				case PcLink.Event.BUTTON -> minecraft.mouseHandler.onButton(window, new MouseButtonInfo(event.b(), event.d()), event.a());
				case PcLink.Event.SCROLL -> minecraft.mouseHandler.onScroll(window, event.dx(), event.dy());
				default -> CrtConsole.LOGGER.warn("Unknown input event {}", event.type());
			}
		}
		boolean hasWorld = PcRifts.hasWorld();
		if (hasWorld && !hadWorld) {
			noteWorld(minecraft);
		}
		hadWorld = hasWorld;
		link.setGuestHasWorld(hasWorld);
		PcRifts.INSTANCE.update(true, link.hostHasWorld());
		if (link.travelsToGuest() != travellersSeen) {
			travellersSeen = link.travelsToGuest();
			PcRifts.arrive(true);
		}
		suspendUnlessAttended(minecraft, hasWorld);
		// A player who sits at a PC in here wants what the game on that PC wants.
		link.setWishes(minecraft.mouseHandler.isMouseGrabbed() || PcManager.get().inputScreen(window) != null && PcManager.get().wantsMouseGrabbed(), textInput);
	}

	/** So that the host can open the same world next time. */
	private static void noteWorld(Minecraft minecraft) {
		try {
			String folder = PcManager.worldFolder(minecraft.getSingleplayerServer()).getFileName().toString();
			Files.writeString(minecraft.gameDirectory.toPath().resolve(WORLD_FILE), folder);
		} catch (IOException e) {
			CrtConsole.LOGGER.warn("Cannot note which world is open", e);
		}
	}

	/** Whether the world stands still, as the player is in the other game. */
	public static boolean isSuspended() {
		return ACTIVE && Minecraft.getInstance().gui != null && Minecraft.getInstance().gui.screen() instanceof SuspendedScreen;
	}

	/** Lets the world stand still while the player is not in it, and go on when they are. */
	private static void suspendUnlessAttended(Minecraft minecraft, boolean hasWorld) {
		boolean suspended = minecraft.gui.screen() instanceof SuspendedScreen;
		if (hasWorld && !link.attended() && !suspended && !minecraft.player.isDeadOrDying()) {
			wasAtPc = minecraft.gui.screen() instanceof PcScreen;
			if (minecraft.player.containerMenu != minecraft.player.inventoryMenu) {
				minecraft.player.closeContainer();
			}
			minecraft.gui.setScreen(new SuspendedScreen());
		} else if (suspended && link.attended()) {
			minecraft.gui.setScreen(null);
			if (wasAtPc) {
				PcManager.get().sitDownAgain();
			}
		}
	}

	/** Sends the finished frame to the host. The graphics card needs a moment, so it arrives a frame or two later. */
	public static void sendPicture(RenderTarget target) {
		GpuTexture texture = target.getColorTexture();
		if (link == null || copying || texture == null || target.width != PcLink.WIDTH || target.height != PcLink.HEIGHT) {
			return;
		}
		copying = true;
		GpuBuffer buffer = RenderSystem.getDevice().createBuffer(() -> "PC screen", BUFFER_USAGE, 4L * PcLink.WIDTH * PcLink.HEIGHT);
		RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, 0);
		RenderSystem.queueFencedTask(() -> {
			try (GpuBufferSlice.MappedView view = buffer.map(true, false)) {
				IntBuffer pixels = view.data().asIntBuffer();
				int[] row = new int[PcLink.WIDTH];
				MemorySegment picture = link.nextPicture();
				for (int y = 0; y < PcLink.HEIGHT; y++) {
					pixels.get((PcLink.HEIGHT - 1 - y) * PcLink.WIDTH, row);
					for (int x = 0; x < row.length; x++) {
						row[x] |= 0xFF000000;
					}
					MemorySegment.copy(row, 0, picture, ValueLayout.JAVA_INT, 4L * y * PcLink.WIDTH, row.length);
				}
				link.publishPicture();
			} finally {
				buffer.close();
				copying = false;
			}
		});
	}
}
