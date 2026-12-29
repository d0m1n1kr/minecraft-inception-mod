package dev.crtconsole.block;

import dev.crtconsole.CrtConsole;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data yet: it exists so that the client can draw the picture on the screen. */
public class CrtTvBlockEntity extends BlockEntity {
	public CrtTvBlockEntity(BlockPos pos, BlockState state) {
		super(CrtConsole.CRT_TV_ENTITY, pos, state);
	}
}
