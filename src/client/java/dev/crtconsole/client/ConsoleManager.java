package dev.crtconsole.client;

import dev.crtconsole.CrtConsole;
import dev.crtconsole.block.CanvasBlock;
import dev.crtconsole.block.ConsoleBlock;
import dev.crtconsole.client.emu.ConsoleSystem;
import dev.crtconsole.client.emu.EmulatorSession;
import dev.crtconsole.client.emu.Rom;
import dev.crtconsole.client.emu.RomLibrary;
import dev.crtconsole.client.screen.PlayScreen;
import dev.crtconsole.client.screen.RomSelectScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The console this player has switched on, if any: at most one at a time, because a libretro core
 * can run only one game in a process. It stays on when the player stops playing and walks around,
 * pauses with the game and when the player is far away, and goes off when its block is gone or
 * the player leaves the world.
 *
 * <p>Everything a console needs lies in the folder "crtconsole" of the game folder: the cores in
 * "cores", BIOS files in "system", and for each kind of console its games in "roms/&lt;id&gt;" and
 * their saves in "saves/&lt;id&gt;".
 *
 * <p>Belongs to the client's main thread.
 */
public final class ConsoleManager {
	private static final double PAUSE_DISTANCE = 32, HEARING_DISTANCE = 16;
	// The player may walk up to the huge picture and around it.
	private static final double CANVAS_PAUSE_DISTANCE = 256, CANVAS_HEARING_DISTANCE = 256;
	private static final ConsoleManager INSTANCE = new ConsoleManager();

	private final Minecraft minecraft = Minecraft.getInstance();
	private final ScreenTexture texture = new ScreenTexture(CrtConsole.id("screen"));

	private @Nullable EmulatorSession session;
	private @Nullable ConsoleSystem system;
	private @Nullable BlockCanvas canvas;
	private @Nullable OpenAlOutput audio;
	private @Nullable BlockPos pos;
	private @Nullable ResourceKey<Level> dimension;

	public static ConsoleManager get() {
		return INSTANCE;
	}

	private ConsoleManager() {
	}

	/** The player used the television at this place. */
	public void use(BlockPos pos) {
		ConsoleSystem here = systemAt(pos);
		if (here != null) {
			if (isRunningAt(pos)) {
				lookAtCanvas();
			}
			minecraft.gui.setScreen(isRunningAt(pos) ? new PlayScreen(this, here) : new RomSelectScreen(this, pos, here));
		}
	}

	/** The folder where the player puts the games of a kind of console. */
	public RomLibrary library(ConsoleSystem system) {
		return new RomLibrary(folder("roms").resolve(system.type().id()), system);
	}

	/** The running console, or null if none is on. */
	public @Nullable EmulatorSession session() {
		return session;
	}

	public boolean isRunningAt(BlockPos pos) {
		return session != null && pos.equals(this.pos) && minecraft.level != null && minecraft.level.dimension().equals(dimension);
	}

	/**
	 * Switches the console at this place on with a game. A console running elsewhere goes off.
	 *
	 * @throws IOException with a message for the player if the core or the game cannot be read
	 */
	public void start(BlockPos pos, ConsoleSystem system, RomLibrary.Entry game) throws IOException {
		if (minecraft.level == null) {
			return;
		}
		Path core = folder("cores").resolve(system.coreFileName());
		if (!Files.isRegularFile(core)) {
			throw new IOException("The " + system.name() + " core is missing. Put " + core.getFileName() + " into " + core.getParent());
		}
		BlockState block = minecraft.level.getBlockState(pos);
		boolean onCanvas = block.getBlock() instanceof CanvasBlock;
		if (onCanvas && !BlockCanvas.fits(minecraft.level, pos)) {
			throw new IOException("The picture would reach above the top of the world. Put the console further down.");
		}
		Rom rom = library(system).read(game);
		stop();
		Path saves = folder("saves").resolve(system.type().id());
		Files.createDirectories(folder("system"));
		Files.createDirectories(saves);
		this.system = system;
		this.pos = pos.immutable();
		this.dimension = minecraft.level.dimension();
		this.audio = new OpenAlOutput((float) (onCanvas ? CANVAS_HEARING_DISTANCE : HEARING_DISTANCE));
		updateAudio();
		this.session = new EmulatorSession(
			new EmulatorSession.Setup(core, folder("system"), saves, folder("cache"), system.coreOptions()), rom, audio);
		if (onCanvas) {
			this.canvas = new BlockCanvas(minecraft.level, pos, block.getValue(CanvasBlock.FACING));
			lookAtCanvas();
		}
		CrtConsole.LOGGER.info("{} at {} started with {}", system.name(), pos.toShortString(), rom.fileName());
	}

	/** Switches the console off. Does nothing if none is on. */
	public void stop() {
		if (session != null) {
			session.close();
			if (canvas != null) {
				canvas.erase();
				canvas = null;
			}
			session = null;
			system = null;
			audio = null;
			pos = null;
			dimension = null;
			texture.close();
		}
	}

	/**
	 * The player clicked, with either button. A click on the huge picture, however far away it is,
	 * takes the joypad up again.
	 *
	 * @return whether the click was meant for the picture and is used up
	 */
	public boolean clickCanvas() {
		if (canvas == null || system == null || minecraft.player == null || minecraft.gui.screen() != null
				|| minecraft.hitResult != null && minecraft.hitResult.getType() != HitResult.Type.MISS) {
			return false;
		}
		Vec3 eye = minecraft.player.getEyePosition();
		Vec3 hit = canvas.hit(eye, minecraft.player.getLookAngle());
		if (hit == null) {
			return false;
		}
		// A hill between the player and the picture catches the click.
		HitResult inTheWay = minecraft.level.clip(new ClipContext(eye, hit, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, minecraft.player));
		if (inTheWay.getType() != HitResult.Type.MISS) {
			return false;
		}
		lookAtCanvas();
		minecraft.gui.setScreen(new PlayScreen(this, system));
		return true;
	}

	/** Once per client tick. */
	void tick() {
		if (session == null) {
			return;
		}
		if (minecraft.level == null || minecraft.player == null || !minecraft.level.dimension().equals(dimension) || systemAt(pos) != system
				|| minecraft.level.getBlockState(pos).getBlock() instanceof CanvasBlock != (canvas != null)) {
			stop();
			return;
		}
		String error = session.error();
		if (error != null) {
			CrtConsole.LOGGER.error("Console stopped: {}", error);
			stop();
			minecraft.player.sendSystemMessage(Component.translatable("crtconsole.stopped", error));
			return;
		}
		double pauseDistance = canvas != null ? CANVAS_PAUSE_DISTANCE : PAUSE_DISTANCE;
		boolean far = minecraft.player.distanceToSqr(Vec3.atCenterOf(pos)) > pauseDistance * pauseDistance;
		session.setPaused(far || minecraft.isPaused());
		updateAudio();
		if (canvas != null) {
			readFrame();
			canvas.draw();
		}
	}

	/** A chunk arrived from the server. */
	void chunkLoaded(ChunkPos chunk) {
		if (canvas != null) {
			canvas.chunkLoaded(chunk.x(), chunk.z());
		}
	}

	/** Whether the running console shows its picture as a huge wall of blocks. */
	public boolean hasCanvas() {
		return canvas != null;
	}

	/** Turns the player's view to the huge picture, if there is one. */
	private void lookAtCanvas() {
		if (canvas != null && minecraft.player != null) {
			minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, canvas.center());
		}
	}

	private void readFrame() {
		session.readNewFrame((abgr, width, height) -> {
			texture.upload(abgr, width, height);
			if (canvas != null) {
				canvas.setPicture(abgr, width, height);
			}
		});
	}

	/**
	 * The texture with the picture of the console at this place, brought up to date; null if no
	 * console is on there or it has no picture yet. For the render thread.
	 */
	@Nullable Identifier screenTexture(BlockPos pos) {
		return isRunningAt(pos) ? screenTexture() : null;
	}

	/** The texture with the picture of the running console, brought up to date; null if there is none. */
	public @Nullable Identifier screenTexture() {
		if (session == null) {
			return null;
		}
		readFrame();
		return texture.hasPicture() ? texture.id() : null;
	}

	/** The kind of console at a place in the player's world, or null if none stands there. */
	private @Nullable ConsoleSystem systemAt(@Nullable BlockPos pos) {
		if (minecraft.level == null || pos == null || !(minecraft.level.getBlockState(pos).getBlock() instanceof ConsoleBlock console)) {
			return null;
		}
		// The running console's own description, so that it compares equal to itself.
		return system != null && system.type() == console.console() ? system : ConsoleSystem.of(console.console());
	}

	private void updateAudio() {
		if (audio != null && pos != null) {
			audio.setPosition(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
			audio.setGain(minecraft.options.getSoundSourceVolume(SoundSource.RECORDS));
		}
	}

	private Path folder(String name) {
		return minecraft.gameDirectory.toPath().resolve(CrtConsole.MOD_ID).resolve(name);
	}
}
