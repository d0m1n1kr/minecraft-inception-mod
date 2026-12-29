package dev.crtconsole.client;

import dev.crtconsole.CrtConsole;
import dev.crtconsole.client.emu.AudioOutput;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

/**
 * Plays a console's sound through Minecraft's OpenAL device, as one mono source at a place in the
 * world, so that it gets quieter with distance like other sounds.
 *
 * <p>The source is fed in small pieces as the emulator makes them, to keep the delay short. The
 * emulator's clock and the sound card's clock drift apart, so the playback speed follows the
 * amount of sound waiting: a little faster when too much waits, a little slower when too little.
 *
 * <p>{@link #setPosition} and {@link #setGain} may be called from any thread; the rest belongs to
 * the emulator thread.
 */
public final class OpenAlOutput implements AudioOutput {
	private static final int TARGET_MILLIS = 60;
	private static final int MAX_MILLIS = 180;
	private static final float MAX_PITCH_CHANGE = 0.01F;
	// AL_EXT_source_distance_model, as Minecraft's own channels use it.
	private static final int AL_DISTANCE_MODEL = 0xD000;

	private final float hearingDistance;
	private volatile float x, y, z;
	private volatile float gain = 1;

	private int source;
	private final ArrayDeque<int[]> queued = new ArrayDeque<>(); // {buffer, frames}
	private final ArrayDeque<Integer> freeBuffers = new ArrayDeque<>();
	private int queuedFrames;
	private ShortBuffer mono = ByteBuffer.allocateDirect(2 * 2048).order(ByteOrder.nativeOrder()).asShortBuffer();
	private boolean failureLogged;
	private boolean startLogged;

	/** @param hearingDistance how many blocks away the sound has faded to nothing */
	public OpenAlOutput(float hearingDistance) {
		this.hearingDistance = hearingDistance;
	}

	public void setPosition(double x, double y, double z) {
		this.x = (float) x;
		this.y = (float) y;
		this.z = (float) z;
	}

	/** Volume from 0 to 1. */
	public void setGain(float gain) {
		this.gain = gain;
	}

	@Override
	public void write(short[] interleaved, int frames, int sampleRate) {
		try {
			if (source == 0 || !AL10.alIsSource(source)) {
				// First use, or Minecraft restarted its sound system and took our source with it.
				createSource();
			}
			boolean ranDry = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_STOPPED;
			reclaimPlayedBuffers();
			if (ranDry) {
				// The console was paused or an emulated frame took too long. A stopped source counts
				// every buffer it is given as played already, so the queue would never fill up again
				// and the console would stay silent. Back at its start it collects buffers.
				AL10.alSourceRewind(source);
			}
			AL10.alSource3f(source, AL10.AL_POSITION, x, y, z);
			AL10.alSourcef(source, AL10.AL_GAIN, gain);

			int targetFrames = sampleRate * TARGET_MILLIS / 1000;
			if (queuedFrames <= sampleRate * MAX_MILLIS / 1000) {
				enqueue(interleaved, frames, sampleRate);
			}
			float fill = Math.clamp((queuedFrames - targetFrames) / (float) targetFrames, -1, 1);
			AL10.alSourcef(source, AL10.AL_PITCH, 1 + MAX_PITCH_CHANGE * fill);
			if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING && queuedFrames >= targetFrames) {
				AL10.alSourcePlay(source);
				if (!startLogged) {
					startLogged = true;
					boolean playing = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING;
					CrtConsole.LOGGER.info("Console sound {} at {} Hz", playing ? "plays" : "does not start", sampleRate);
				}
			}
			AL10.alGetError();
		} catch (RuntimeException | LinkageError e) {
			// No sound device right now. Try again with the next piece.
			source = 0;
			if (!failureLogged) {
				failureLogged = true;
				CrtConsole.LOGGER.warn("Console sound is not available", e);
			}
		}
	}

	@Override
	public void close() {
		try {
			if (source != 0 && AL10.alIsSource(source)) {
				AL10.alSourceStop(source);
				AL10.alDeleteSources(source);
				queued.forEach(q -> AL10.alDeleteBuffers(q[0]));
				freeBuffers.forEach(AL10::alDeleteBuffers);
				AL10.alGetError();
			}
		} catch (RuntimeException | LinkageError e) {
			// The sound system is gone already, and our source with it.
		}
		source = 0;
	}

	private void createSource() {
		queued.clear();
		freeBuffers.clear();
		queuedFrames = 0;
		AL10.alGetError();
		source = AL10.alGenSources();
		if (AL10.alGetError() != AL10.AL_NO_ERROR || source == 0) {
			source = 0;
			throw new IllegalStateException("OpenAL has no free sound source");
		}
		AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_FALSE);
		AL10.alSourcei(source, AL_DISTANCE_MODEL, AL11.AL_LINEAR_DISTANCE);
		AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, hearingDistance);
		AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1);
		AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, 0);
	}

	private void reclaimPlayedBuffers() {
		for (int played = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED); played > 0 && !queued.isEmpty(); played--) {
			int[] oldest = queued.poll();
			AL10.alSourceUnqueueBuffers(source, new int[] {oldest[0]});
			queuedFrames -= oldest[1];
			freeBuffers.add(oldest[0]);
		}
	}

	private void enqueue(short[] interleaved, int frames, int sampleRate) {
		if (mono.capacity() < frames) {
			mono = ByteBuffer.allocateDirect(2 * frames).order(ByteOrder.nativeOrder()).asShortBuffer();
		}
		mono.clear();
		for (int i = 0; i < frames; i++) {
			mono.put((short) ((interleaved[2 * i] + interleaved[2 * i + 1]) >> 1));
		}
		mono.flip();
		Integer free = freeBuffers.poll();
		int buffer = free != null ? free : AL10.alGenBuffers();
		AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, mono, sampleRate);
		AL10.alSourceQueueBuffers(source, buffer);
		queued.add(new int[] {buffer, frames});
		queuedFrames += frames;
	}
}
