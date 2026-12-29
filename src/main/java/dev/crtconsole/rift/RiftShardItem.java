package dev.crtconsole.rift;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

/** Tears a rift open where it is used, for as long as one that opens by chance. It is used up. Sneaking players open it outward. */
public class RiftShardItem extends Item {
	public RiftShardItem(Item.Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		Player player = context.getPlayer();
		RiftGate gate = RiftGate.Holder.gate;
		boolean outward = RiftBlock.chooseOutward(context.isSecondaryUseActive());
		if (gate == null || !gate.isOpen(outward)) {
			tell(player, "crtconsole.rift.closed");
			return InteractionResult.FAIL;
		}
		BlockPlaceContext place = new BlockPlaceContext(context);
		BlockPos pos = place.getClickedPos();
		if (!level.getBlockState(pos).canBeReplaced(place) || !level.getBlockState(pos.above()).canBeReplaced(place)) {
			tell(player, "crtconsole.rift.no_room");
			return InteractionResult.FAIL;
		}
		RiftBlock.open(level, pos, RiftBlock.Kind.FADING, outward);
		if (player == null || !player.hasInfiniteMaterials()) {
			context.getItemInHand().shrink(1);
		}
		return InteractionResult.SUCCESS;
	}

	private static void tell(Player player, String message) {
		if (player != null) {
			player.sendOverlayMessage(Component.translatable(message));
		}
	}
}
