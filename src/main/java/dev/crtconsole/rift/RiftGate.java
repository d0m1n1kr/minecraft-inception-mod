package dev.crtconsole.rift;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The ways to the other Minecrafts: inward to the one on the PC, outward to the one this one runs
 * in. The client part of the mod provides it.
 */
public interface RiftGate {
	/** Set once at start; null on a dedicated server, where rifts lead nowhere. */
	final class Holder {
		public static volatile @Nullable RiftGate gate;

		private Holder() {
		}
	}

	/** Whether the Minecraft in this direction has a world open to arrive in. From any thread. */
	boolean isOpen(boolean outward);

	/** Whether this is the player at this computer; others cannot follow. From any thread. */
	boolean isTraveller(UUID player);

	/** The traveller's things are on their way: show the other game and tell it. From the server thread. */
	void departed(boolean outward);
}
