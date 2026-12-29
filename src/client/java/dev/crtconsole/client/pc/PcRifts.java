package dev.crtconsole.client.pc;

import dev.crtconsole.rift.RiftGate;
import dev.crtconsole.rift.RiftTravel;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;

/** Connects the rifts of this Minecraft with those of the one on its PC, or of the one it runs in. */
public final class PcRifts implements RiftGate {
	static final PcRifts INSTANCE = new PcRifts();

	private volatile boolean inwardOpen, outwardOpen;
	private volatile UUID traveller;

	private PcRifts() {
	}

	public static void register() {
		Holder.gate = INSTANCE;
	}

	/** From the client thread, regularly: whether the game in this direction has a world open. */
	void update(boolean outward, boolean open) {
		Minecraft minecraft = Minecraft.getInstance();
		traveller = minecraft.player == null ? null : minecraft.player.getUUID();
		if (outward) {
			outwardOpen = open && hasWorld();
		} else {
			inwardOpen = open && hasWorld();
		}
	}

	/** Whether this Minecraft has a world of its own open, not one of a server. */
	static boolean hasWorld() {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft.level != null && minecraft.player != null && minecraft.getSingleplayerServer() != null;
	}

	/** Lets the player of this game come out of the rift. From the client thread. */
	static void arrive(boolean fromOutside) {
		Minecraft minecraft = Minecraft.getInstance();
		IntegratedServer server = minecraft.getSingleplayerServer();
		if (server == null || minecraft.player == null) {
			return;
		}
		UUID id = minecraft.player.getUUID();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player != null) {
				RiftTravel.arrive(player, fromOutside);
			}
		});
	}

	@Override
	public boolean isOpen(boolean outward) {
		return outward ? outwardOpen : inwardOpen;
	}

	@Override
	public boolean isTraveller(UUID player) {
		return player.equals(traveller);
	}

	@Override
	public void departed(boolean outward) {
		Minecraft minecraft = Minecraft.getInstance();
		minecraft.execute(() -> {
			if (outward) {
				PcGuest.link().travelToHost();
			} else {
				PcManager.get().travelToGuest();
			}
		});
	}
}
