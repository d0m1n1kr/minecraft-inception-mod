package dev.crtconsole.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One pixel of the huge picture. It looks like concrete but leaves light alone, because thousands
 * of them change every second. It exists only in the client's copy of the world, so it can be
 * neither touched nor aimed at: the server would not know what the player is standing on.
 */
public class CanvasPixelBlock extends Block {
	/** How dark the pixel is, from 1 (light gray) to 3 (black). The lightest shade of the console is no block at all. */
	public static final IntegerProperty SHADE = IntegerProperty.create("shade", 1, 3);

	/** The direction the player looks through the picture: its faces have the shade's colour, the others are lighter. */
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

	public CanvasPixelBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(SHADE, 3).setValue(AXIS, Direction.Axis.Z));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	/** The faces between two pixels are never seen. */
	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction side) {
		return neighbour.is(this);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SHADE, AXIS);
	}
}
