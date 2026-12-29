package dev.crtconsole.client.pc;

import com.mojang.blaze3d.platform.Window;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.crtconsole.CrtConsole;
import dev.crtconsole.block.PcBlock;
import dev.crtconsole.client.ScreenTexture;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import dev.crtconsole.rift.RiftSpawner;
import dev.crtconsole.rift.RiftTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

/**
 * The PC the player has switched on, if any: a second Minecraft that runs hidden and shows its
 * picture on the block. It stays on when the player gets up, and goes off when its block is gone,
 * the player leaves the world or quits the game on it.
 *
 * <p>Belongs to the client's main thread.
 */
public final class PcManager {
	private static final PcManager INSTANCE = new PcManager();

	private final Minecraft minecraft = Minecraft.getInstance();
	private final ScreenTexture texture = new ScreenTexture(CrtConsole.id("pc_screen"), FilterMode.LINEAR);
	private final int[] pixels = new int[PcLink.WIDTH * PcLink.HEIGHT];

	private @Nullable Process process;
	private @Nullable PcLink link;
	private @Nullable PcSpeaker speaker;
	private @Nullable BlockPos pos;
	private @Nullable ResourceKey<Level> dimension;
	private int shownSerial;
	private int travellersSeen;
	private boolean travelling;
	private boolean riftOpened;
	/** Whether the player is on the way back into the other game, which still starts. */
	private boolean returning;
	/** Whether this game ends because the traveller left the other one; how it ends is a field for the tests. */
	private boolean quitting;
	private Runnable quit = () -> Minecraft.getInstance().stop();
	/** The folder of the world the PC stands in, and what was noted there last. */
	private @Nullable Path worldFolder;
	private @Nullable PcRecord noted;
	// For going on after a new start: whether this world was asked for its record, what it said, and how long we wait.
	private boolean recordRead;
	private @Nullable PcRecord toResume;
	private volatile @Nullable Boolean away;
	private int waited;
	private boolean large;

	public static PcManager get() {
		return INSTANCE;
	}

	private PcManager() {
	}

	/** The player used the PC at this place. A PC that runs elsewhere moves here. */
	public void use(BlockPos pos) {
		if (!PcGuest.mayStartAnother()) {
			minecraft.gui.hud.setOverlayMessage(Component.translatable("crtconsole.pc.nested"), false);
			return;
		}
		if (process == null) {
			try {
				toResume = null;
				start("");
			} catch (IOException e) {
				CrtConsole.LOGGER.error("The PC does not start", e);
				tell(Component.translatable("crtconsole.pc.failed", e.getMessage()));
				return;
			}
		}
		this.pos = pos.immutable();
		this.dimension = minecraft.level.dimension();
		placeSpeaker();
		minecraft.gui.setScreen(new PcScreen(this));
	}

	private void start(String world) throws IOException {
		minecraft.options.save();
		Path host = minecraft.gameDirectory.toPath().toAbsolutePath().normalize();
		Path guest = host.resolve(CrtConsole.MOD_ID).resolve("pc");
		Files.createDirectories(guest);
		// A new name each time: Windows does not let go of a file while the last game still ends.
		deleteOldLinks(guest);
		Path linkFile = guest.resolve("screen-" + System.currentTimeMillis() + ".link");
		link = PcLink.create(linkFile);
		try {
			process = PcProcess.start(host, guest, linkFile, world);
		} catch (IOException e) {
			link.close();
			link = null;
			throw e;
		}
		shownSerial = 0;
		travellersSeen = 0;
		riftOpened = false;
		noted = null;
		worldFolder = minecraft.getSingleplayerServer() != null ? worldFolder(minecraft.getSingleplayerServer()) : null;
		speaker = new PcSpeaker(link);
		speaker.start();
		CrtConsole.LOGGER.info("PC started as process {}", process.pid());
	}

	private static void deleteOldLinks(Path folder) throws IOException {
		try (DirectoryStream<Path> links = Files.newDirectoryStream(folder, "screen*.link")) {
			for (Path link : links) {
				try {
					Files.deleteIfExists(link);
				} catch (IOException e) {
					CrtConsole.LOGGER.debug("{} is still in use", link);
				}
			}
		}
	}

	/** Switches the PC off. The second Minecraft saves its world and ends by itself. If this world is opened again, both go on. */
	public void stop() {
		if (process == null) {
			return;
		}
		Process ending = process;
		link.requestStop();
		// Once it has started up it answers within a frame; saving may take a while.
		ending.onExit().orTimeout(30, TimeUnit.SECONDS).exceptionally(_ -> {
			ending.destroy();
			return ending;
		});
		forget();
	}

	private void placeSpeaker() {
		// A traveller has left the body here behind, wherever that is: the sound is all around.
		speaker.place(travelling && minecraft.player != null ? minecraft.player.blockPosition() : pos, minecraft.options.getSoundSourceVolume(SoundSource.RECORDS));
	}

	private void forget() {
		speaker.stop();
		speaker = null;
		link.close();
		link = null;
		process = null;
		pos = null;
		dimension = null;
		travelling = false;
		returning = false;
		quitting = false;
		worldFolder = null;
		PcRifts.INSTANCE.update(false, false);
		texture.close();
	}

	/** Once per client tick. */
	public void tick() {
		if (process == null) {
			resumeIfNoted();
			return;
		}
		if (!process.isAlive()) {
			int code = process.exitValue();
			boolean everShown = link.serial() > 0, wasTravelling = travelling;
			if (code == 0 && wasTravelling) {
				quitWithTraveller();
				return;
			}
			if (code == 0) {
				switchedOff();
			}
			forget();
			CrtConsole.LOGGER.info("PC ended with code {}", code);
			if (wasTravelling) {
				tell(Component.translatable("crtconsole.rift.things_elsewhere"));
			}
			if (code != 0 || !everShown) {
				tell(Component.translatable("crtconsole.pc.failed", "crtconsole/pc/output.log"));
			}
		} else if (minecraft.level == null) {
			stop();
		} else if (isPcGone()) {
			switchedOff();
			stop();
		} else {
			placeSpeaker();
			tickRifts();
			if (!quitting) {
				note();
			}
		}
	}

	static Path worldFolder(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
	}

	private static Path guestFolder() {
		return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve(CrtConsole.MOD_ID).resolve("pc");
	}

	/** Notes the state of the PC with the world, whenever it changes. */
	private void note() {
		if (worldFolder == null || returning) {
			return; // On the way back the old note still holds.
		}
		boolean guestHasWorld = link.guestHasWorld();
		if (noted != null && noted.pos().equals(pos) && noted.dimension().equals(dimension) && noted.travelling() == travelling
				&& noted.world().isEmpty() != guestHasWorld) {
			return;
		}
		String world = "";
		if (guestHasWorld) {
			try {
				world = Files.readString(guestFolder().resolve(PcGuest.WORLD_FILE)).strip();
			} catch (IOException e) {
				CrtConsole.LOGGER.warn("Cannot tell which world is open on the PC", e);
			}
		}
		noted = new PcRecord(pos, dimension, world, travelling, process.pid());
		noted.write(worldFolder);
	}

	/** The player switched the PC off: nothing to go on with next time. */
	private void switchedOff() {
		if (worldFolder != null) {
			PcRecord.delete(worldFolder);
		}
	}

	/** After a world was opened: if the PC was on when it was closed, starts it again, and takes the player back if they were in there. */
	private void resumeIfNoted() {
		if (!PcRifts.hasWorld()) {
			recordRead = false;
			toResume = null;
			return;
		}
		if (!recordRead) {
			recordRead = true;
			waited = 0;
			away = null;
			IntegratedServer server = minecraft.getSingleplayerServer();
			toResume = PcGuest.mayStartAnother() ? PcRecord.read(worldFolder(server)) : null;
			UUID id = minecraft.player.getUUID();
			server.execute(() -> {
				ServerPlayer player = server.getPlayerList().getPlayer(id);
				away = player != null && RiftTravel.isAway(player);
			});
		}
		if (away == null) {
			return;
		}
		boolean isAway = away;
		PcRecord record = toResume;
		if (record != null && waited++ < 700 && ProcessHandle.of(record.pid()).filter(ProcessHandle::isAlive).isPresent()) {
			return; // The second Minecraft of last time still saves its world.
		}
		away = null;
		toResume = null;
		if (record == null) {
			tellIfAway(isAway);
			return;
		}
		String world = Files.exists(guestFolder().resolve("saves").resolve(record.world()).resolve("level.dat")) ? record.world() : "";
		// Only who has left their body can go on in there.
		boolean goBack = record.travelling() && isAway && !world.isEmpty();
		try {
			start(world);
		} catch (IOException e) {
			CrtConsole.LOGGER.error("The PC does not start again", e);
			tell(Component.translatable("crtconsole.pc.failed", e.getMessage()));
			tellIfAway(isAway);
			return;
		}
		pos = record.pos();
		dimension = record.dimension();
		placeSpeaker();
		if (goBack) {
			travelling = true;
			returning = true;
			minecraft.gui.setScreen(new PcScreen(this));
		} else {
			tellIfAway(isAway);
		}
	}

	private void tellIfAway(boolean isAway) {
		if (isAway) {
			tell(Component.translatable("crtconsole.rift.things_elsewhere"));
		}
	}

	/** Whether the player is on the way back into the other game, which still starts. */
	boolean isReturning() {
		return returning;
	}

	/** The player does not want to wait for the other game. */
	void stayHere() {
		travelling = false;
		returning = false;
		tellIfAway(true);
	}

	/** Whether the player can see that the block is gone; far away or in another dimension they cannot. */
	private boolean isPcGone() {
		return minecraft.level.dimension().equals(dimension) && minecraft.level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)
			&& !(minecraft.level.getBlockState(pos).getBlock() instanceof PcBlock);
	}

	/**
	 * The traveller has left the world over there: they are done playing, so this game ends as well.
	 * What was noted stays, and the next time they go on in there.
	 */
	private void quitWithTraveller() {
		if (!quitting) {
			quitting = true;
			CrtConsole.LOGGER.info("The traveller quits the game");
			quit.run();
		}
	}

	private void tickRifts() {
		boolean guestHasWorld = link.guestHasWorld();
		link.setHostHasWorld(PcRifts.hasWorld());
		link.setAttended(minecraft.gui.screen() instanceof PcScreen);
		PcRifts.INSTANCE.update(false, guestHasWorld);
		if (link.travelsToHost() != travellersSeen) {
			travellersSeen = link.travelsToHost();
			travelling = false;
			if (minecraft.gui.screen() instanceof PcScreen) {
				minecraft.gui.setScreen(null);
			}
			PcRifts.arrive(false);
		} else if (returning) {
			returning = !guestHasWorld;
		} else if (travelling && !guestHasWorld) {
			quitWithTraveller();
			return;
		}
		if (guestHasWorld && !riftOpened && PcRifts.hasWorld() && minecraft.level.dimension().equals(dimension) && !isPcGone()) {
			riftOpened = true;
			BlockPos pc = pos;
			Direction side = minecraft.level.getBlockState(pos).getValue(PcBlock.FACING).getCounterClockWise();
			ResourceKey<Level> where = dimension;
			minecraft.getSingleplayerServer().execute(() -> RiftSpawner.openBeside(minecraft.getSingleplayerServer().getLevel(where), pc, side));
		}
	}

	/** The player went through a rift: from now on this window is the other game. */
	void travelToGuest() {
		if (link == null) {
			return;
		}
		travelling = true;
		link.travelToGuest();
		minecraft.gui.setScreen(new PcScreen(this));
	}

	/** Goes on where the player was when this game was made to stand still. */
	void sitDownAgain() {
		if (process != null) {
			minecraft.gui.setScreen(new PcScreen(this));
		}
	}

	/** Whether the player is in the other game, not just sitting in front of it. */
	public boolean isTravelling() {
		return travelling;
	}

	public boolean isOn() {
		return process != null;
	}

	/** The picture of the PC at this place, or null if none is on there or it still starts. */
	public @Nullable Identifier screenTexture(BlockPos pos) {
		return pos.equals(this.pos) ? screenTexture() : null;
	}

	@Nullable Identifier screenTexture() {
		if (link == null) {
			return null;
		}
		int serial = link.serial();
		if (serial != shownSerial) {
			shownSerial = serial;
			link.readPicture(pixels);
			texture.upload(pixels, PcLink.WIDTH, PcLink.HEIGHT);
		}
		return texture.hasPicture() ? texture.id() : null;
	}

	/** How many pictures the second game has sent since it started. */
	public int picturesShown() {
		return link != null ? link.serial() : 0;
	}

	/** The loudest sample the second game has sent so far, from 0 to 32768. */
	public int loudestSound() {
		return speaker != null ? speaker.loudest() : 0;
	}

	/** The last picture as ABGR, {@link PcLink#WIDTH} pixels in a row. */
	public int[] picture() {
		return pixels;
	}

	public boolean wantsMouseGrabbed() {
		return link != null && link.mouseGrabbed();
	}

	boolean wantsText() {
		return link != null && link.textInput();
	}

	void send(PcLink.Event event) {
		if (link != null) {
			link.send(event);
		}
	}

	/** Whether the player wants the picture to fill the window rather than play on the monitor in the world. */
	boolean isLarge() {
		return large;
	}

	void toggleLarge() {
		large = !large;
	}

	/** Whether the second game fills the window, so that nothing of this world can be seen. */
	public boolean coversWindow() {
		return process != null && minecraft.gui != null && minecraft.gui.screen() instanceof PcScreen && monitorInUse() == null;
	}

	/** The monitor the player plays on in the world, or null if the picture fills the window: by choice, or as the player stands behind it. */
	@Nullable PcMonitor monitorInUse() {
		if (large || travelling || pos == null || minecraft.level == null || minecraft.player == null || !(minecraft.gui.screen() instanceof PcScreen)) {
			return null;
		}
		BlockState state = minecraft.level.getBlockState(pos);
		if (!(state.getBlock() instanceof PcBlock)) {
			return null;
		}
		PcMonitor monitor = PcMonitor.of(pos, state);
		return monitor.isSeenFrom(minecraft.player.getEyePosition()) ? monitor : null;
	}

	/** The screen that takes the input for the PC, or null if the player does not sit at it. */
	public @Nullable PcScreen inputScreen(long window) {
		Window own = minecraft.getWindow();
		return own != null && window == own.handle() && minecraft.gui != null && minecraft.gui.screen() instanceof PcScreen screen ? screen : null;
	}

	private void tell(Component message) {
		if (minecraft.player != null) {
			minecraft.player.sendSystemMessage(message);
		}
	}
}
