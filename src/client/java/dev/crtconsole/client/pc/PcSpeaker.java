package dev.crtconsole.client.pc;

import dev.crtconsole.client.OpenAlOutput;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.core.BlockPos;

/** The host's side of the PC's sound: plays what the guest sends at the place of the PC. */
final class PcSpeaker {
	private static final float HEARING_DISTANCE = 16;
	private static final long PAUSE_NANOS = 4_000_000;

	private final PcLink link;
	private final OpenAlOutput output = new OpenAlOutput(HEARING_DISTANCE);
	private final Thread thread = new Thread(this::play, "PC speaker");
	private volatile boolean running = true;
	private volatile int loudest;

	PcSpeaker(PcLink link) {
		this.link = link;
		thread.setDaemon(true);
	}

	void start() {
		thread.start();
	}

	void place(BlockPos pos, float gain) {
		output.setPosition(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		output.setGain(gain);
	}

	/** The loudest sample so far, from 0 to 32768. */
	int loudest() {
		return loudest;
	}

	/** Returns when nothing uses the link any more. */
	void stop() {
		running = false;
		try {
			thread.join();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void play() {
		short[] piece = new short[2 * PcLink.SAMPLE_RATE / 50];
		while (running) {
			int frames = link.readSound(piece);
			if (frames == 0) {
				LockSupport.parkNanos(PAUSE_NANOS);
				continue;
			}
			for (int i = 0; i < 2 * frames; i++) {
				loudest = Math.max(loudest, Math.abs(piece[i]));
			}
			output.write(piece, frames, PcLink.SAMPLE_RATE);
		}
		output.close();
	}
}
