package dev.crtconsole.client.emu;

/** Where a session's sound goes. Both methods are called on the session's emulator thread. */
public interface AudioOutput {
	/**
	 * Plays 16 bit stereo sound, interleaved left/right.
	 *
	 * @param sampleRate frames per second; a console may change it while a game runs
	 */
	void write(short[] interleaved, int frames, int sampleRate);

	void close();
}
