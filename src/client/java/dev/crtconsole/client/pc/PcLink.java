package dev.crtconsole.client.pc;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.VarHandle;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * The wire between the player's Minecraft (the host) and the second Minecraft that runs inside a
 * PC block (the guest): a file that both processes map into memory. The guest writes pictures, sound and
 * what it wants from keyboard and mouse, the host writes input events.
 *
 * <p>Each field has one writer. Input is a ring with one writer and one reader; pictures go round
 * three buffers, so the host reads one the guest is not writing.
 */
public final class PcLink implements AutoCloseable {
	public static final int WIDTH = 800, HEIGHT = 600;
	/** Sound is 16 bit stereo at this rate. */
	static final int SAMPLE_RATE = 48000;

	/** One input event. What the numbers mean depends on the type; see the constants. */
	public record Event(int type, int a, int b, int c, int d, double x, double y, double dx, double dy) {
		/** a: action, b: scancode, c: keycode, d: modifiers. */
		public static final int KEY = 1;
		/** a: code point. */
		public static final int CHARACTER = 2;
		/** x, y: place in the picture; dx, dy: movement. */
		public static final int MOVE = 3;
		/** a: action, b: button, d: modifiers. */
		public static final int BUTTON = 4;
		/** dx, dy: how far. */
		public static final int SCROLL = 5;
	}

	private static final int GRABBED = 0, TEXT = 4, SERIAL = 8, STOP = 12, HEAD = 16, TAIL = 20, SOUND_HEAD = 24,
		GUEST_WORLD = 28, HOST_WORLD = 32, TO_GUEST = 36, TO_HOST = 40, ATTENDED = 44;
	private static final int EVENTS = 4096, EVENT_BYTES = 64, EVENT_COUNT = 1024;
	private static final int PICTURES = EVENTS + EVENT_BYTES * EVENT_COUNT, PICTURE_BYTES = 4 * WIDTH * HEIGHT, PICTURE_COUNT = 3;
	private static final int SOUND = PICTURES + PICTURE_BYTES * PICTURE_COUNT, SOUND_FRAMES = 1 << 14, SOUND_FRAME_BYTES = 4;
	/** A host that is further behind than this skips ahead, to keep sound and picture together. */
	private static final int MAX_SOUND_LAG = SAMPLE_RATE / 5;
	private static final VarHandle INT = ValueLayout.JAVA_INT.varHandle();
	private static final ValueLayout.OfInt I = ValueLayout.JAVA_INT;
	private static final ValueLayout.OfDouble D = ValueLayout.JAVA_DOUBLE;

	private final Arena arena = Arena.ofShared();
	private final MemorySegment memory;
	private int soundTail; // The host's own.

	private PcLink(Path file, boolean create) throws IOException {
		long size = SOUND + (long) SOUND_FRAME_BYTES * SOUND_FRAMES;
		if (create) {
			Files.deleteIfExists(file); // Never clear a file an older guest may still have mapped.
		}
		StandardOpenOption[] options = create
			? new StandardOpenOption[] {StandardOpenOption.CREATE_NEW, StandardOpenOption.READ, StandardOpenOption.WRITE}
			: new StandardOpenOption[] {StandardOpenOption.READ, StandardOpenOption.WRITE};
		try (FileChannel channel = FileChannel.open(file, options)) {
			memory = channel.map(FileChannel.MapMode.READ_WRITE, 0, size, arena);
		}
	}

	static PcLink create(Path file) throws IOException {
		return new PcLink(file, true);
	}

	static PcLink open(Path file) throws IOException {
		return new PcLink(file, false);
	}

	// The guest's side.

	/** Where to write the next picture: pixels as ABGR, top row first. {@link #publishPicture} shows it. */
	MemorySegment nextPicture() {
		return picture(get(SERIAL) + 1);
	}

	void publishPicture() {
		set(SERIAL, get(SERIAL) + 1);
	}

	/** Tells the host whether a world is open to arrive in. */
	void setGuestHasWorld(boolean has) {
		set(GUEST_WORLD, has ? 1 : 0);
	}

	boolean hostHasWorld() {
		return get(HOST_WORLD) != 0;
	}

	/** Counts the travellers that came from the host. */
	int travelsToGuest() {
		return get(TO_GUEST);
	}

	boolean attended() {
		return get(ATTENDED) != 0;
	}

	void travelToHost() {
		set(TO_HOST, get(TO_HOST) + 1);
	}

	void writeSound(short[] interleaved, int frames) {
		int head = get(SOUND_HEAD);
		for (int i = 0; i < frames; i++) {
			long at = soundAt(head + i);
			memory.set(ValueLayout.JAVA_SHORT, at, interleaved[2 * i]);
			memory.set(ValueLayout.JAVA_SHORT, at + 2, interleaved[2 * i + 1]);
		}
		set(SOUND_HEAD, head + frames);
	}

	void setWishes(boolean mouseGrabbed, boolean textInput) {
		set(GRABBED, mouseGrabbed ? 1 : 0);
		set(TEXT, textInput ? 1 : 0);
	}

	/** The next input event, or null if none waits. */
	Event poll() {
		int tail = get(TAIL);
		if (tail == get(HEAD)) {
			return null;
		}
		long at = eventAt(tail);
		Event event = new Event(memory.get(I, at), memory.get(I, at + 4), memory.get(I, at + 8), memory.get(I, at + 12), memory.get(I, at + 16),
			memory.get(D, at + 24), memory.get(D, at + 32), memory.get(D, at + 40), memory.get(D, at + 48));
		set(TAIL, tail + 1);
		return event;
	}

	boolean stopRequested() {
		return get(STOP) != 0;
	}

	// The host's side.

	/** Whether the player is in the guest or sits at the PC. Otherwise the guest stands still. */
	void setAttended(boolean attended) {
		set(ATTENDED, attended ? 1 : 0);
	}

	void setHostHasWorld(boolean has) {
		set(HOST_WORLD, has ? 1 : 0);
	}

	boolean guestHasWorld() {
		return get(GUEST_WORLD) != 0;
	}

	void travelToGuest() {
		set(TO_GUEST, get(TO_GUEST) + 1);
	}

	/** Counts the travellers that came from the guest. */
	int travelsToHost() {
		return get(TO_HOST);
	}

	/** Counts the pictures the guest has shown so far. */
	int serial() {
		return get(SERIAL);
	}

	void readPicture(int[] abgr) {
		MemorySegment.copy(picture(get(SERIAL)), I, 0, abgr, 0, WIDTH * HEIGHT);
	}

	/** Reads as much new sound as there is and fits. Returns the number of frames, one for each pair of samples. */
	int readSound(short[] interleaved) {
		int head = get(SOUND_HEAD);
		if (head - soundTail > MAX_SOUND_LAG) {
			soundTail = head - interleaved.length / 2;
		}
		int frames = Math.min(head - soundTail, interleaved.length / 2);
		for (int i = 0; i < frames; i++) {
			long at = soundAt(soundTail + i);
			interleaved[2 * i] = memory.get(ValueLayout.JAVA_SHORT, at);
			interleaved[2 * i + 1] = memory.get(ValueLayout.JAVA_SHORT, at + 2);
		}
		soundTail += frames;
		return frames;
	}

	/** Whether the guest wants the mouse to turn the view, without a pointer. */
	boolean mouseGrabbed() {
		return get(GRABBED) != 0;
	}

	/** Whether the guest wants typed characters. */
	boolean textInput() {
		return get(TEXT) != 0;
	}

	/** Sends an event. It is lost if the guest has not read the last thousand: it hangs or still starts. */
	void send(Event event) {
		int head = get(HEAD);
		if (head - get(TAIL) >= EVENT_COUNT) {
			return;
		}
		long at = eventAt(head);
		memory.set(I, at, event.type());
		memory.set(I, at + 4, event.a());
		memory.set(I, at + 8, event.b());
		memory.set(I, at + 12, event.c());
		memory.set(I, at + 16, event.d());
		memory.set(D, at + 24, event.x());
		memory.set(D, at + 32, event.y());
		memory.set(D, at + 40, event.dx());
		memory.set(D, at + 48, event.dy());
		set(HEAD, head + 1);
	}

	void requestStop() {
		set(STOP, 1);
	}

	@Override
	public void close() {
		arena.close();
	}

	private MemorySegment picture(int serial) {
		return memory.asSlice(PICTURES + (long) Math.floorMod(serial, PICTURE_COUNT) * PICTURE_BYTES, PICTURE_BYTES);
	}

	private static long eventAt(int index) {
		return EVENTS + (long) Math.floorMod(index, EVENT_COUNT) * EVENT_BYTES;
	}

	private static long soundAt(int frame) {
		return SOUND + (long) Math.floorMod(frame, SOUND_FRAMES) * SOUND_FRAME_BYTES;
	}

	private int get(int field) {
		return (int) INT.getAcquire(memory, (long) field);
	}

	private void set(int field, int value) {
		INT.setRelease(memory, (long) field, value);
	}
}
