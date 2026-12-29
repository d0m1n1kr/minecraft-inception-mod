package dev.crtconsole.client.pc;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.locks.LockSupport;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.SOFTLoopback;

/**
 * The guest's sound: OpenAL mixes it into memory instead of playing it, at the pace of the clock,
 * and it goes to the host, which plays it where the PC stands.
 */
public final class PcGuestSound {
	private static final int PIECE_FRAMES = PcLink.SAMPLE_RATE / 100;
	private static final long PIECE_NANOS = 10_000_000;
	private static final int ALC_OUTPUT_LIMITER_SOFT = 0x199A;

	private static volatile Thread thread;

	private PcGuestSound() {
	}

	public static long openDevice() {
		long device = SOFTLoopback.alcLoopbackOpenDeviceSOFT((ByteBuffer) null);
		if (device == 0) {
			throw new IllegalStateException("OpenAL cannot mix into memory");
		}
		return device;
	}

	/** The form of the sound, which such a device needs to be told: 16 bit stereo. */
	public static IntBuffer contextAttributes() {
		return BufferUtils.createIntBuffer(9).put(new int[] {
			SOFTLoopback.ALC_FORMAT_CHANNELS_SOFT, SOFTLoopback.ALC_STEREO_SOFT,
			SOFTLoopback.ALC_FORMAT_TYPE_SOFT, SOFTLoopback.ALC_SHORT_SOFT,
			ALC10.ALC_FREQUENCY, PcLink.SAMPLE_RATE,
			ALC_OUTPUT_LIMITER_SOFT, 1, 0}).flip();
	}

	public static void start(long device) {
		stop();
		Thread mixer = new Thread(() -> mix(device), "PC sound");
		mixer.setDaemon(true);
		thread = mixer;
		mixer.start();
	}

	/** Must be called before the device is closed: it returns when nothing uses it any more. */
	public static void stop() {
		Thread mixer = thread;
		thread = null;
		if (mixer != null) {
			LockSupport.unpark(mixer);
			try {
				mixer.join();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}

	private static void mix(long device) {
		short[] piece = new short[2 * PIECE_FRAMES];
		long next = System.nanoTime();
		while (thread == Thread.currentThread()) {
			SOFTLoopback.alcRenderSamplesSOFT(device, piece, PIECE_FRAMES);
			PcGuest.link().writeSound(piece, PIECE_FRAMES);
			next = Math.max(next + PIECE_NANOS, System.nanoTime() - 5 * PIECE_NANOS);
			for (long wait; thread == Thread.currentThread() && (wait = next - System.nanoTime()) > 0; ) {
				LockSupport.parkNanos(wait);
			}
		}
	}
}
