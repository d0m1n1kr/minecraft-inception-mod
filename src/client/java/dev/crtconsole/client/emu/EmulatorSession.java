package dev.crtconsole.client.emu;

import dev.crtconsole.libretro.LibretroCore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

/**
 * A console that is switched on: one game running in a libretro core on a thread of its own, at
 * the console's speed. The battery memory of the cartridge is read from the save folder at the
 * start and written back while the game runs and at the end.
 *
 * <p>Thread-safe: any thread may call any method.
 */
public final class EmulatorSession implements AutoCloseable {
	/** Receives a picture: pixels as ABGR (the byte order R, G, B, A in memory), row length width. */
	@FunctionalInterface
	public interface FrameReader {
		void read(int[] abgr, int width, int height);
	}

	/**
	 * What a console needs besides the game.
	 *
	 * @param coreLibrary the libretro core that emulates the console
	 * @param systemDir where the core looks for BIOS files
	 * @param saveDir where battery memory and saved states of the games go
	 * @param cacheDir where a game from an archive is unpacked if the core reads games only from files
	 * @param coreOptions settings of the core by their libretro names
	 */
	public record Setup(Path coreLibrary, Path systemDir, Path saveDir, Path cacheDir, Map<String, String> coreOptions) {
	}

	private static final long SAVE_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(10);

	private final Setup setup;
	private final Path saveDir;
	private final Rom rom;
	private final AudioOutput audio;
	private final Thread thread;
	private final Queue<Consumer<LibretroCore>> commands = new ConcurrentLinkedQueue<>();

	private final Object frameLock = new Object();
	private int[] frame = new int[0];
	private int frameWidth;
	private int frameHeight;
	private long frameSerial;
	private long frameSerialRead;
	// Emulator thread only: the largest picture the game has shown.
	private int largestWidth;
	private int largestHeight;

	private volatile boolean running = true;
	private volatile boolean paused;
	private volatile int joypad;
	private volatile float leftStickX, leftStickY, rightStickX, rightStickY;
	private volatile float pointerX, pointerY;
	private volatile boolean pointerPressed;
	private volatile float aspectRatio = 4f / 3f;
	private volatile String error;
	private volatile String notice;

	/** Switches the console on. A failure to start shows up in {@link #error()}. */
	public EmulatorSession(Setup setup, Rom rom, AudioOutput audio) {
		this.setup = setup;
		this.saveDir = setup.saveDir();
		this.rom = rom;
		this.audio = audio;
		this.thread = new Thread(this::run, "CRT Console emulator");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	public String romName() {
		return rom.baseName();
	}

	/** Which buttons of the first joypad are held: bit n is LibretroCore.BUTTON_n. */
	public void setJoypad(int buttonMask) {
		joypad = buttonMask;
	}

	/**
	 * Tilts the sticks of the first joypad: x from -1 (left) to 1 (right), y from -1 (up) to 1 (down).
	 * Consoles without sticks ignore it.
	 */
	public void setSticks(float leftX, float leftY, float rightX, float rightY) {
		leftStickX = leftX;
		leftStickY = leftY;
		rightStickX = rightX;
		rightStickY = rightY;
	}

	/**
	 * Puts the pen on the console's touch screen or lifts it. The place is given within the whole
	 * picture: x from 0 (left edge) to 1 (right edge), y from 0 (top) to 1 (bottom).
	 */
	public void setPointer(float x, float y, boolean pressed) {
		pointerX = x;
		pointerY = y;
		pointerPressed = pressed;
	}

	/** A paused console keeps its state but neither time nor sound goes on. */
	public void setPaused(boolean paused) {
		this.paused = paused;
	}

	public void reset() {
		commands.add(LibretroCore::reset);
	}

	/** Stores the whole state of the machine in the save folder, replacing the one stored before. */
	public void saveState() {
		commands.add(core -> {
			try {
				writeAtomically(stateFile(), core.saveState());
				notice = "State saved";
			} catch (IOException | RuntimeException e) {
				notice = "Could not save the state: " + e.getMessage();
			}
		});
	}

	/** Goes back to the state that {@link #saveState()} stored. */
	public void loadState() {
		commands.add(core -> {
			try {
				if (!Files.exists(stateFile())) {
					notice = "No saved state yet";
					return;
				}
				core.restoreState(Files.readAllBytes(stateFile()));
				notice = "State loaded";
			} catch (IOException | RuntimeException e) {
				notice = "Could not load the state: " + e.getMessage();
			}
		});
	}

	/**
	 * Hands the newest picture to the reader if there is one it has not seen yet.
	 *
	 * @return whether the reader was called
	 */
	public boolean readNewFrame(FrameReader reader) {
		synchronized (frameLock) {
			if (frameSerial == frameSerialRead) {
				return false;
			}
			frameSerialRead = frameSerial;
			reader.read(frame, frameWidth, frameHeight);
			return true;
		}
	}

	/** Width divided by height of the picture on a television. */
	public float aspectRatio() {
		return aspectRatio;
	}

	/** Why the console stopped by itself, or null while it runs. */
	public String error() {
		return error;
	}

	/** A message for the player about the last save or load, once; null if there is none. */
	public String takeNotice() {
		String n = notice;
		notice = null;
		return n;
	}

	/** Switches the console off and waits until the battery memory is written. */
	@Override
	public void close() {
		running = false;
		LockSupport.unpark(thread);
		try {
			thread.join(3000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void run() {
		try (LibretroCore core = new LibretroCore(setup.coreLibrary(), setup.systemDir(), saveDir, setup.coreOptions())) {
			if (!core.needsFile()) {
				core.loadGame(rom.fileName(), rom.bytes());
			} else if (rom.file() != null) {
				core.loadGame(rom.file());
			} else {
				// The core opens the game's file itself: give it one.
				Path unpacked = setup.cacheDir().resolve(rom.fileName());
				writeAtomically(unpacked, rom.bytes());
				core.loadGame(unpacked);
			}
			if (Files.exists(saveRamFile())) {
				core.restoreSaveRam(Files.readAllBytes(saveRamFile()));
			}
			byte[] savedRam = core.saveRam();
			core.setAudioSink((samples, frames) -> audio.write(samples, frames, (int) Math.round(core.sampleRate())));
			try {
				long next = System.nanoTime();
				long nextSave = next + SAVE_INTERVAL_NANOS;
				while (running) {
					for (Consumer<LibretroCore> command; (command = commands.poll()) != null; ) {
						command.accept(core);
					}
					if (paused) {
						LockSupport.parkNanos(20_000_000);
						next = System.nanoTime();
						continue;
					}
					core.setJoypad(0, joypad);
					core.setStick(0, LibretroCore.STICK_LEFT, leftStickX, leftStickY);
					core.setStick(0, LibretroCore.STICK_RIGHT, rightStickX, rightStickY);
					core.setPointer(pointerX, pointerY, pointerPressed);
					core.run();
					publishFrame(core);

					long now = System.nanoTime();
					if (now >= nextSave) {
						savedRam = writeSaveRamIfChanged(core, savedRam);
						nextSave = now + SAVE_INTERVAL_NANOS;
					}
					// Asked again for every frame: some consoles change their frame rate with the picture mode.
					long frameNanos = (long) (1e9 / core.framesPerSecond());
					next += frameNanos;
					if (next < now - 5 * frameNanos) {
						next = now; // Too far behind to catch up: do not run fast to make up for it.
					}
					for (long wait; running && (wait = next - System.nanoTime()) > 0; ) {
						LockSupport.parkNanos(wait);
					}
				}
			} finally {
				audio.close();
				writeSaveRamIfChanged(core, savedRam);
			}
		} catch (IOException | RuntimeException e) {
			error = e.getMessage() != null ? e.getMessage() : e.toString();
		}
	}

	/**
	 * Copies the core's picture to where the reader finds it. A console switches between picture
	 * sizes while a game runs (the Super Nintendo between 256 and 512 columns, 224 and 448 rows), so
	 * a smaller picture is enlarged by whole factors towards the largest one the game has shown so
	 * far: the reader sees a new size only when the game first uses a finer picture, not at every
	 * switch back and forth.
	 */
	private void publishFrame(LibretroCore core) {
		int width = core.frameWidth();
		int height = core.frameHeight();
		if (width == 0 || height == 0) {
			return;
		}
		largestWidth = Math.max(largestWidth, width);
		largestHeight = Math.max(largestHeight, height);
		int repeatX = largestWidth / width;
		int repeatY = largestHeight / height;
		int outWidth = width * repeatX;
		int outHeight = height * repeatY;
		int[] argb = core.framePixels();
		synchronized (frameLock) {
			if (frame.length < outWidth * outHeight) {
				frame = new int[outWidth * outHeight];
			}
			for (int y = 0; y < height; y++) {
				int in = y * width;
				int rowStart = y * repeatY * outWidth;
				int out = rowStart;
				for (int x = 0; x < width; x++) {
					int p = argb[in++];
					int abgr = (p & 0xFF00FF00) | (p & 0xFF) << 16 | (p >> 16) & 0xFF;
					for (int r = 0; r < repeatX; r++) {
						frame[out++] = abgr;
					}
				}
				for (int r = 1; r < repeatY; r++) {
					System.arraycopy(frame, rowStart, frame, rowStart + r * outWidth, outWidth);
				}
			}
			frameWidth = outWidth;
			frameHeight = outHeight;
			frameSerial++;
		}
		aspectRatio = core.aspectRatio();
	}

	private byte[] writeSaveRamIfChanged(LibretroCore core, byte[] last) {
		byte[] now = core.saveRam();
		if (now.length == 0 || Arrays.equals(now, last)) {
			return last;
		}
		try {
			writeAtomically(saveRamFile(), now);
			return now;
		} catch (IOException e) {
			notice = "Could not write the game's save file: " + e.getMessage();
			return last;
		}
	}

	private Path saveRamFile() {
		return saveDir.resolve(rom.baseName() + ".srm");
	}

	private Path stateFile() {
		return saveDir.resolve(rom.baseName() + ".state");
	}

	private static void writeAtomically(Path file, byte[] data) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.write(temp, data);
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
