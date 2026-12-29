package dev.crtconsole.libretro;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * One loaded libretro core with at most one game.
 *
 * <p>A libretro core keeps its state in globals, so a core library can run only one game at a time
 * in a process. Every method, {@link #close()} included, must be called from the same thread: the
 * core calls back into this object from inside {@link #run()}.
 *
 * <p>After {@link #run()} the picture is in {@link #framePixels()} (ARGB, row length
 * {@link #frameWidth()}) and the sound went to the {@link AudioSink}.
 */
public final class LibretroCore implements AutoCloseable {
	/** Receives the sound of one {@link LibretroCore#run()}: 16 bit stereo, interleaved left/right. */
	@FunctionalInterface
	public interface AudioSink {
		void samples(short[] interleaved, int frames);
	}

	/** Bit numbers in a joypad's button mask, as libretro numbers them. */
	public static final int BUTTON_B = 0, BUTTON_Y = 1, BUTTON_SELECT = 2, BUTTON_START = 3,
		BUTTON_UP = 4, BUTTON_DOWN = 5, BUTTON_LEFT = 6, BUTTON_RIGHT = 7,
		BUTTON_A = 8, BUTTON_X = 9, BUTTON_L = 10, BUTTON_R = 11, BUTTON_L2 = 12, BUTTON_R2 = 13;

	/** The two sticks of a joypad, for {@link #setStick}. */
	public static final int STICK_LEFT = 0, STICK_RIGHT = 1;

	private static final int API_VERSION = 1;
	private static final int DEVICE_MASK = 0xFF;
	private static final int DEVICE_JOYPAD = 1;
	private static final int DEVICE_ANALOG = 5;
	private static final int DEVICE_POINTER = 6;
	private static final int DEVICE_ID_JOYPAD_MASK = 256;
	private static final int DEVICE_ID_POINTER_X = 0, DEVICE_ID_POINTER_Y = 1, DEVICE_ID_POINTER_PRESSED = 2;
	private static final int MEMORY_SAVE_RAM = 0;

	private static final int ENV_GET_CAN_DUPE = 3;
	private static final int ENV_GET_SYSTEM_DIRECTORY = 9;
	private static final int ENV_SET_PIXEL_FORMAT = 10;
	private static final int ENV_GET_VARIABLE = 15;
	private static final int ENV_SET_VARIABLES = 16;
	private static final int ENV_GET_VARIABLE_UPDATE = 17;
	private static final int ENV_GET_LOG_INTERFACE = 27;
	private static final int ENV_GET_SAVE_DIRECTORY = 31;
	private static final int ENV_SET_SYSTEM_AV_INFO = 32;
	private static final int ENV_SET_GEOMETRY = 37;
	private static final int ENV_GET_INPUT_BITMASKS = 51 | 0x10000;

	private static final int LOG_ERROR = 3;

	private static final int PIXEL_0RGB1555 = 0;
	private static final int PIXEL_XRGB8888 = 1;
	private static final int PIXEL_RGB565 = 2;

	private static final ValueLayout.OfShort SHORT_LE = ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
	private static final ValueLayout.OfInt INT_LE = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

	private static final StructLayout GAME_INFO = MemoryLayout.structLayout(
		ADDRESS.withName("path"), ADDRESS.withName("data"), JAVA_LONG.withName("size"), ADDRESS.withName("meta"));
	private static final StructLayout SYSTEM_INFO = MemoryLayout.structLayout(
		ADDRESS.withName("library_name"), ADDRESS.withName("library_version"), ADDRESS.withName("valid_extensions"),
		JAVA_BOOLEAN.withName("need_fullpath"), JAVA_BOOLEAN.withName("block_extract"), MemoryLayout.paddingLayout(6));
	/** geometry: base_width, base_height, max_width, max_height, aspect_ratio; padding; timing: fps, sample_rate. */
	private static final StructLayout AV_INFO = MemoryLayout.structLayout(
		JAVA_INT.withName("base_width"), JAVA_INT.withName("base_height"),
		JAVA_INT.withName("max_width"), JAVA_INT.withName("max_height"),
		JAVA_FLOAT.withName("aspect_ratio"), MemoryLayout.paddingLayout(4),
		JAVA_DOUBLE.withName("fps"), JAVA_DOUBLE.withName("sample_rate"));

	private final Arena arena = Arena.ofShared();
	private final MemorySegment systemDir;
	private final MemorySegment saveDir;
	private MemorySegment logCallback = MemorySegment.NULL;
	private String lastLoggedError = "";

	private final MethodHandle retroDeinit;
	private final MethodHandle retroLoadGame;
	private final MethodHandle retroUnloadGame;
	private final MethodHandle retroGetSystemAvInfo;
	private final MethodHandle retroRun;
	private final MethodHandle retroReset;
	private final MethodHandle retroGetMemoryData;
	private final MethodHandle retroGetMemorySize;
	private final MethodHandle retroSerializeSize;
	private final MethodHandle retroSerialize;
	private final MethodHandle retroUnserialize;

	private final String name;
	private final String version;
	private final String extensions;
	private final boolean needsFullPath;

	private int pixelFormat = PIXEL_0RGB1555;
	private int[] framePixels = new int[0];
	private int frameWidth;
	private int frameHeight;
	private float aspectRatio = 4f / 3f;
	private double fps = 60;
	private double sampleRate = 44100;

	private short[] audioBuffer = new short[4096];
	private int audioFrames;
	private AudioSink audioSink = (_, _) -> { };
	private final int[] joypads = new int[2];
	private final short[][] sticks = new short[2][4]; // per port: left x, left y, right x, right y
	private short pointerX, pointerY;
	private boolean pointerPressed;
	private final Map<String, String> options;
	private final Map<String, String> optionDefaults = new HashMap<>();
	private final Map<String, MemorySegment> optionValues = new HashMap<>();

	private boolean gameLoaded;
	private boolean closed;

	/**
	 * Loads the core library and initialises it.
	 *
	 * @param systemDir where the core looks for BIOS files
	 * @param saveDir where the core may write its own save files
	 * @param options settings of the core by their libretro names, such as which renderer it uses;
	 *     a setting not named gets the core's default
	 */
	public LibretroCore(Path library, Path systemDir, Path saveDir, Map<String, String> options) {
		this.options = Map.copyOf(options);
		try {
			this.systemDir = arena.allocateFrom(systemDir.toAbsolutePath().toString());
			this.saveDir = arena.allocateFrom(saveDir.toAbsolutePath().toString());

			Linker linker = Linker.nativeLinker();
			SymbolLookup lib = SymbolLookup.libraryLookup(library.toAbsolutePath(), arena);

			MethodHandle apiVersion = bind(linker, lib, "retro_api_version", FunctionDescriptor.of(JAVA_INT));
			int api = (int) apiVersion.invokeExact();
			if (api != API_VERSION) {
				throw new LibretroException(library.getFileName() + " speaks libretro API " + api + ", expected " + API_VERSION);
			}

			retroDeinit = bind(linker, lib, "retro_deinit", FunctionDescriptor.ofVoid());
			retroLoadGame = bind(linker, lib, "retro_load_game", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
			retroUnloadGame = bind(linker, lib, "retro_unload_game", FunctionDescriptor.ofVoid());
			retroGetSystemAvInfo = bind(linker, lib, "retro_get_system_av_info", FunctionDescriptor.ofVoid(ADDRESS));
			retroRun = bind(linker, lib, "retro_run", FunctionDescriptor.ofVoid());
			retroReset = bind(linker, lib, "retro_reset", FunctionDescriptor.ofVoid());
			retroGetMemoryData = bind(linker, lib, "retro_get_memory_data", FunctionDescriptor.of(ADDRESS, JAVA_INT));
			retroGetMemorySize = bind(linker, lib, "retro_get_memory_size", FunctionDescriptor.of(JAVA_LONG, JAVA_INT));
			retroSerializeSize = bind(linker, lib, "retro_serialize_size", FunctionDescriptor.of(JAVA_LONG));
			retroSerialize = bind(linker, lib, "retro_serialize", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_LONG));
			retroUnserialize = bind(linker, lib, "retro_unserialize", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_LONG));

			MethodHandles.Lookup lookup = MethodHandles.lookup();
			logCallback = linker.upcallStub(
				lookup.findVirtual(LibretroCore.class, "onLog", MethodType.methodType(void.class, int.class, MemorySegment.class)).bindTo(this),
				FunctionDescriptor.ofVoid(JAVA_INT, ADDRESS), arena);
			setCallback(linker, lib, lookup, "retro_set_environment", "onEnvironment",
				MethodType.methodType(boolean.class, int.class, MemorySegment.class),
				FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT, ADDRESS));
			setCallback(linker, lib, lookup, "retro_set_video_refresh", "onVideoRefresh",
				MethodType.methodType(void.class, MemorySegment.class, int.class, int.class, long.class),
				FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT, JAVA_INT, JAVA_LONG));
			setCallback(linker, lib, lookup, "retro_set_audio_sample", "onAudioSample",
				MethodType.methodType(void.class, short.class, short.class),
				FunctionDescriptor.ofVoid(JAVA_SHORT, JAVA_SHORT));
			setCallback(linker, lib, lookup, "retro_set_audio_sample_batch", "onAudioSampleBatch",
				MethodType.methodType(long.class, MemorySegment.class, long.class),
				FunctionDescriptor.of(JAVA_LONG, ADDRESS, JAVA_LONG));
			setCallback(linker, lib, lookup, "retro_set_input_poll", "onInputPoll",
				MethodType.methodType(void.class),
				FunctionDescriptor.ofVoid());
			setCallback(linker, lib, lookup, "retro_set_input_state", "onInputState",
				MethodType.methodType(short.class, int.class, int.class, int.class, int.class),
				FunctionDescriptor.of(JAVA_SHORT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT));

			MemorySegment info = arena.allocate(SYSTEM_INFO);
			bind(linker, lib, "retro_get_system_info", FunctionDescriptor.ofVoid(ADDRESS)).invokeExact(info);
			name = string(info.get(ADDRESS, 0));
			version = string(info.get(ADDRESS, 8));
			extensions = string(info.get(ADDRESS, 16));
			needsFullPath = info.get(JAVA_BOOLEAN, 24);

			bind(linker, lib, "retro_init", FunctionDescriptor.ofVoid()).invokeExact();
		} catch (Throwable t) {
			arena.close();
			throw wrap("Could not load libretro core " + library, t);
		}
	}

	public String name() {
		return name;
	}

	public String version() {
		return version;
	}

	/** File extensions the core accepts, lower case, separated by '|'. */
	public String extensions() {
		return extensions;
	}

	/** Whether the core reads the game from its file itself, so that {@link #loadGame(String, byte[])} is not possible. */
	public boolean needsFile() {
		return needsFullPath;
	}

	/** Starts the game in a file. A game already running is ended first. */
	public void loadGame(Path rom) throws IOException {
		String path = rom.toAbsolutePath().toString();
		loadGame(path, needsFullPath ? null : Files.readAllBytes(rom));
	}

	/**
	 * Starts a game from memory, for a core that does not need a file ({@link #needsFile()}).
	 * A game already running is ended first.
	 *
	 * @param name the game's file name; the core derives the kind of game and save file names from it
	 */
	public void loadGame(String name, byte[] data) {
		ensureOpen();
		if (data == null && !needsFullPath) {
			throw new IllegalArgumentException("No game data");
		}
		if (data != null && needsFullPath) {
			throw new LibretroException(this.name + " loads games only from a file");
		}
		unloadGame();
		try (Arena call = Arena.ofConfined()) {
			MemorySegment gameInfo = call.allocate(GAME_INFO);
			gameInfo.set(ADDRESS, 0, call.allocateFrom(name));
			if (data != null) {
				MemorySegment bytes = call.allocate(data.length);
				MemorySegment.copy(data, 0, bytes, ValueLayout.JAVA_BYTE, 0, data.length);
				gameInfo.set(ADDRESS, 8, bytes);
				gameInfo.set(JAVA_LONG, 16, data.length);
			}
			boolean ok;
			try {
				ok = (boolean) retroLoadGame.invokeExact(gameInfo);
			} catch (Throwable t) {
				throw wrap("retro_load_game failed", t);
			}
			if (!ok) {
				String reason = lastLoggedError.isEmpty() || lastLoggedError.contains("%") ? "" : ": " + lastLoggedError;
				throw new LibretroException(this.name + " does not accept " + name + reason);
			}
			gameLoaded = true;

			MemorySegment av = call.allocate(AV_INFO);
			try {
				retroGetSystemAvInfo.invokeExact(av);
			} catch (Throwable t) {
				throw wrap("retro_get_system_av_info failed", t);
			}
			readGeometry(av);
			fps = av.get(JAVA_DOUBLE, 24);
			sampleRate = av.get(JAVA_DOUBLE, 32);
		}
	}

	/** Emulates one video frame. */
	public void run() {
		ensureOpen();
		if (!gameLoaded) {
			throw new IllegalStateException("No game loaded");
		}
		audioFrames = 0;
		try {
			retroRun.invokeExact();
		} catch (Throwable t) {
			throw wrap("retro_run failed", t);
		}
		if (audioFrames > 0) {
			audioSink.samples(audioBuffer, audioFrames);
		}
	}

	/** Presses the console's reset button. */
	public void reset() {
		ensureOpen();
		if (gameLoaded) {
			try {
				retroReset.invokeExact();
			} catch (Throwable t) {
				throw wrap("retro_reset failed", t);
			}
		}
	}

	/**
	 * The picture of the last frame as ARGB; only the first frameWidth * frameHeight entries count.
	 * A game may change the size of its picture from frame to frame.
	 */
	public int[] framePixels() {
		return framePixels;
	}

	public int frameWidth() {
		return frameWidth;
	}

	public int frameHeight() {
		return frameHeight;
	}

	/** Width divided by height of the picture as the console shows it on a television. */
	public float aspectRatio() {
		return aspectRatio;
	}

	public double framesPerSecond() {
		return fps;
	}

	public double sampleRate() {
		return sampleRate;
	}

	public void setAudioSink(AudioSink sink) {
		this.audioSink = sink;
	}

	/** Sets which buttons of a joypad are held: bit n is button n (see the BUTTON_ constants). */
	public void setJoypad(int port, int buttonMask) {
		joypads[port] = buttonMask;
	}

	/**
	 * Tilts a stick of a joypad: x from -1 (left) to 1 (right), y from -1 (up) to 1 (down).
	 *
	 * @param stick {@link #STICK_LEFT} or {@link #STICK_RIGHT}
	 */
	public void setStick(int port, int stick, float x, float y) {
		sticks[port][2 * stick] = (short) Math.round(Math.clamp(x, -1, 1) * 0x7FFF);
		sticks[port][2 * stick + 1] = (short) Math.round(Math.clamp(y, -1, 1) * 0x7FFF);
	}

	/**
	 * Puts the pen on a touch screen or lifts it. The place is given within the whole picture:
	 * x from 0 (left edge) to 1 (right edge), y from 0 (top) to 1 (bottom).
	 */
	public void setPointer(float x, float y, boolean pressed) {
		pointerX = (short) Math.round((Math.clamp(x, 0, 1) * 2 - 1) * 0x7FFF);
		pointerY = (short) Math.round((Math.clamp(y, 0, 1) * 2 - 1) * 0x7FFF);
		pointerPressed = pressed;
	}

	/** The cartridge's battery-backed memory, or an empty array if the game has none. */
	public byte[] saveRam() {
		ensureOpen();
		MemorySegment ram = saveRamSegment();
		return ram == null ? new byte[0] : ram.toArray(ValueLayout.JAVA_BYTE);
	}

	/** Puts back what {@link #saveRam()} returned in an earlier session. */
	public void restoreSaveRam(byte[] data) {
		ensureOpen();
		MemorySegment ram = saveRamSegment();
		if (ram != null) {
			MemorySegment.copy(data, 0, ram, ValueLayout.JAVA_BYTE, 0, (int) Math.min(data.length, ram.byteSize()));
		}
	}

	/** The whole machine state, to continue from later with {@link #restoreState(byte[])}. */
	public byte[] saveState() {
		ensureOpen();
		try (Arena call = Arena.ofConfined()) {
			long size = (long) retroSerializeSize.invokeExact();
			MemorySegment buffer = call.allocate(size);
			if (size == 0 || !(boolean) retroSerialize.invokeExact(buffer, size)) {
				throw new LibretroException(name + " cannot save its state");
			}
			return buffer.toArray(ValueLayout.JAVA_BYTE);
		} catch (Throwable t) {
			throw wrap("retro_serialize failed", t);
		}
	}

	public void restoreState(byte[] state) {
		ensureOpen();
		try (Arena call = Arena.ofConfined()) {
			MemorySegment buffer = call.allocate(state.length);
			MemorySegment.copy(state, 0, buffer, ValueLayout.JAVA_BYTE, 0, state.length);
			if (!(boolean) retroUnserialize.invokeExact(buffer, (long) state.length)) {
				throw new LibretroException(name + " rejects the saved state");
			}
		} catch (Throwable t) {
			throw wrap("retro_unserialize failed", t);
		}
	}

	/** Ends the game, if one runs. Read {@link #saveRam()} before. */
	public void unloadGame() {
		if (gameLoaded) {
			gameLoaded = false;
			try {
				retroUnloadGame.invokeExact();
			} catch (Throwable t) {
				throw wrap("retro_unload_game failed", t);
			}
		}
	}

	@Override
	public void close() {
		if (closed) {
			return;
		}
		try {
			unloadGame();
			retroDeinit.invokeExact();
		} catch (Throwable t) {
			throw wrap("retro_deinit failed", t);
		} finally {
			closed = true;
			arena.close();
		}
	}

	private MemorySegment saveRamSegment() {
		if (!gameLoaded) {
			return null;
		}
		try {
			long size = (long) retroGetMemorySize.invokeExact(MEMORY_SAVE_RAM);
			MemorySegment data = (MemorySegment) retroGetMemoryData.invokeExact(MEMORY_SAVE_RAM);
			return size == 0 || data.equals(MemorySegment.NULL) ? null : data.reinterpret(size);
		} catch (Throwable t) {
			throw wrap("Reading the save memory failed", t);
		}
	}

	private void readGeometry(MemorySegment geometry) {
		int maxWidth = geometry.get(JAVA_INT, 8);
		int maxHeight = geometry.get(JAVA_INT, 12);
		if (framePixels.length < maxWidth * maxHeight) {
			framePixels = new int[maxWidth * maxHeight];
		}
		float aspect = geometry.get(JAVA_FLOAT, 16);
		int baseWidth = geometry.get(JAVA_INT, 0);
		int baseHeight = geometry.get(JAVA_INT, 4);
		aspectRatio = aspect > 0 ? aspect : (float) baseWidth / baseHeight;
	}

	// Callbacks. The core calls them on the thread that called run(), loadGame() or the constructor.

	private boolean onEnvironment(int command, MemorySegment data) {
		try {
			switch (command) {
				case ENV_GET_CAN_DUPE -> {
					data.reinterpret(1).set(JAVA_BOOLEAN, 0, true);
					return true;
				}
				case ENV_GET_SYSTEM_DIRECTORY -> {
					data.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, systemDir);
					return true;
				}
				case ENV_GET_LOG_INTERFACE -> {
					// Some cores call their log function without checking that they got one.
					data.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, logCallback);
					return true;
				}
				case ENV_GET_SAVE_DIRECTORY -> {
					data.reinterpret(ADDRESS.byteSize()).set(ADDRESS, 0, saveDir);
					return true;
				}
				case ENV_SET_PIXEL_FORMAT -> {
					int format = data.reinterpret(4).get(JAVA_INT, 0);
					if (format != PIXEL_0RGB1555 && format != PIXEL_XRGB8888 && format != PIXEL_RGB565) {
						return false;
					}
					pixelFormat = format;
					return true;
				}
				case ENV_SET_VARIABLES -> {
					// The core lists its settings as { key, "Description; default|other|..." }, ended
					// by an entry without key. It relies on getting its defaults back for those nobody
					// has set, so they have to be remembered.
					MemorySegment variables = data.reinterpret(Long.MAX_VALUE);
					for (long at = 0; ; at += 2 * ADDRESS.byteSize()) {
						MemorySegment key = variables.get(ADDRESS, at);
						if (key.equals(MemorySegment.NULL)) {
							break;
						}
						String description = string(variables.get(ADDRESS, at + ADDRESS.byteSize()));
						int values = description.indexOf("; ");
						if (values >= 0) {
							String first = description.substring(values + 2);
							int end = first.indexOf('|');
							optionDefaults.put(string(key), end >= 0 ? first.substring(0, end) : first);
						}
					}
					return true;
				}
				case ENV_GET_VARIABLE -> {
					MemorySegment variable = data.reinterpret(2 * ADDRESS.byteSize());
					String key = string(variable.get(ADDRESS, 0));
					String value = options.getOrDefault(key, optionDefaults.get(key));
					if (value == null) {
						variable.set(ADDRESS, ADDRESS.byteSize(), MemorySegment.NULL);
						return false;
					}
					variable.set(ADDRESS, ADDRESS.byteSize(), optionValues.computeIfAbsent(value, arena::allocateFrom));
					return true;
				}
				case ENV_GET_VARIABLE_UPDATE -> {
					data.reinterpret(1).set(JAVA_BOOLEAN, 0, false);
					return true;
				}
				case ENV_SET_GEOMETRY -> {
					readGeometry(data.reinterpret(20));
					return true;
				}
				case ENV_SET_SYSTEM_AV_INFO -> {
					MemorySegment av = data.reinterpret(AV_INFO.byteSize());
					readGeometry(av);
					fps = av.get(JAVA_DOUBLE, 24);
					sampleRate = av.get(JAVA_DOUBLE, 32);
					return true;
				}
				case ENV_GET_INPUT_BITMASKS -> {
					return true;
				}
				default -> {
					return false;
				}
			}
		} catch (RuntimeException e) {
			// An exception must not travel through native frames: the JVM would end.
			return false;
		}
	}

	/**
	 * The core's log function, printf style. Only the pattern arrives here, not the values to fill
	 * in: a callback with a variable number of arguments cannot be declared, and the caller cleans
	 * up the arguments it passed, so leaving them unread is safe. Errors are kept, unfilled, to
	 * explain a game that does not load.
	 */
	private void onLog(int level, MemorySegment format) {
		try {
			if (level >= LOG_ERROR && !format.equals(MemorySegment.NULL)) {
				lastLoggedError = string(format).strip();
			}
		} catch (RuntimeException e) {
			// Ignore what cannot be read.
		}
	}

	private void onVideoRefresh(MemorySegment data, int width, int height, long pitch) {
		if (data.equals(MemorySegment.NULL)) {
			return; // Same picture as the last frame.
		}
		try {
			if (framePixels.length < width * height) {
				framePixels = new int[width * height];
			}
			MemorySegment src = data.reinterpret(pitch * height);
			int[] dst = framePixels;
			int i = 0;
			switch (pixelFormat) {
				case PIXEL_XRGB8888 -> {
					for (int y = 0; y < height; y++) {
						long row = y * pitch;
						for (int x = 0; x < width; x++) {
							dst[i++] = 0xFF000000 | src.get(INT_LE, row + 4L * x);
						}
					}
				}
				case PIXEL_RGB565 -> {
					for (int y = 0; y < height; y++) {
						long row = y * pitch;
						for (int x = 0; x < width; x++) {
							int p = src.get(SHORT_LE, row + 2L * x) & 0xFFFF;
							int r = p >> 11, g = (p >> 5) & 0x3F, b = p & 0x1F;
							dst[i++] = 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
						}
					}
				}
				default -> {
					for (int y = 0; y < height; y++) {
						long row = y * pitch;
						for (int x = 0; x < width; x++) {
							int p = src.get(SHORT_LE, row + 2L * x) & 0x7FFF;
							int r = p >> 10, g = (p >> 5) & 0x1F, b = p & 0x1F;
							dst[i++] = 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 3 | g >> 2) << 8 | (b << 3 | b >> 2);
						}
					}
				}
			}
			frameWidth = width;
			frameHeight = height;
		} catch (RuntimeException e) {
			// Keep the last good picture.
		}
	}

	private void onAudioSample(short left, short right) {
		ensureAudioCapacity(1);
		audioBuffer[2 * audioFrames] = left;
		audioBuffer[2 * audioFrames + 1] = right;
		audioFrames++;
	}

	private long onAudioSampleBatch(MemorySegment data, long frames) {
		try {
			int count = (int) frames;
			ensureAudioCapacity(count);
			MemorySegment.copy(data.reinterpret(4L * count), SHORT_LE, 0, audioBuffer, 2 * audioFrames, 2 * count);
			audioFrames += count;
		} catch (RuntimeException e) {
			// Drop this batch.
		}
		return frames;
	}

	private void onInputPoll() {
	}

	private short onInputState(int port, int device, int index, int id) {
		switch (device & DEVICE_MASK) {
			case DEVICE_JOYPAD -> {
				if (port < 0 || port >= joypads.length || index != 0) {
					return 0;
				}
				return (short) (id == DEVICE_ID_JOYPAD_MASK ? joypads[port] : (joypads[port] >> id) & 1);
			}
			case DEVICE_ANALOG -> {
				// index: which stick; id: 0 is x, 1 is y. Index 2 would be buttons pressed half way.
				boolean known = port >= 0 && port < sticks.length && (index == STICK_LEFT || index == STICK_RIGHT) && (id == 0 || id == 1);
				return known ? sticks[port][2 * index + id] : 0;
			}
			case DEVICE_POINTER -> {
				if (port != 0 || index != 0) {
					return 0;
				}
				return switch (id) {
					case DEVICE_ID_POINTER_X -> pointerX;
					case DEVICE_ID_POINTER_Y -> pointerY;
					case DEVICE_ID_POINTER_PRESSED -> (short) (pointerPressed ? 1 : 0);
					default -> 0;
				};
			}
			default -> {
				return 0;
			}
		}
	}

	private void ensureAudioCapacity(int moreFrames) {
		int needed = 2 * (audioFrames + moreFrames);
		if (audioBuffer.length < needed) {
			audioBuffer = java.util.Arrays.copyOf(audioBuffer, Math.max(needed, 2 * audioBuffer.length));
		}
	}

	private void ensureOpen() {
		if (closed) {
			throw new IllegalStateException("Core is closed");
		}
	}

	private void setCallback(Linker linker, SymbolLookup lib, MethodHandles.Lookup lookup, String setter,
			String method, MethodType type, FunctionDescriptor descriptor) throws Throwable {
		MethodHandle target = lookup.findVirtual(LibretroCore.class, method, type).bindTo(this);
		MemorySegment stub = linker.upcallStub(target, descriptor, arena);
		bind(linker, lib, setter, FunctionDescriptor.ofVoid(ADDRESS)).invokeExact(stub);
	}

	private static MethodHandle bind(Linker linker, SymbolLookup lib, String symbol, FunctionDescriptor descriptor) {
		MemorySegment address = lib.find(symbol)
			.orElseThrow(() -> new LibretroException("The library has no function " + symbol + ": not a libretro core"));
		return linker.downcallHandle(address, descriptor);
	}

	private static String string(MemorySegment pointer) {
		return pointer.equals(MemorySegment.NULL) ? "" : pointer.reinterpret(Long.MAX_VALUE).getString(0);
	}

	private static LibretroException wrap(String message, Throwable t) {
		if (t instanceof LibretroException e) {
			return e;
		}
		if (t instanceof Error e && !(t instanceof LinkageError)) {
			throw e;
		}
		return new LibretroException(message + ": " + t, t);
	}
}
