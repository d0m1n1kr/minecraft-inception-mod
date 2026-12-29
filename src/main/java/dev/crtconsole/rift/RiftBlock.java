package dev.crtconsole.rift;

import dev.crtconsole.CrtConsole;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A tear between two running Minecrafts, two blocks high. Who walks in comes out at the same place of the other game. */
public class RiftBlock extends Block {
	public enum Kind implements StringRepresentable {
		/** Stays until someone breaks it. */
		STABLE,
		/** Opened by chance, closes after a while. */
		FADING,
		/** The far end of a rift, made for an arrival; closes when the traveller goes back. */
		ECHO;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
	public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);

	/** Whether it leads out to the Minecraft around this one, or in to the one on the PC. The colour shows it. */
	public static final BooleanProperty OUTWARD = BooleanProperty.create("outward");

	private static final int FADING_TICKS = 3 * 60 * 20;
	private static final VoxelShape SHAPE = Block.column(8, 0, 16);

	public RiftBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(HALF, DoubleBlockHalf.LOWER).setValue(KIND, Kind.STABLE).setValue(OUTWARD, false));
	}

	/** Opens a rift whose lower half is at this place, over whatever is there. */
	static void open(ServerLevel level, BlockPos pos, Kind kind, boolean outward) {
		BlockState lower = CrtConsole.RIFT.defaultBlockState().setValue(KIND, kind).setValue(OUTWARD, outward);
		level.setBlock(pos, lower, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		level.setBlock(pos.above(), lower.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_ALL);
		if (kind == Kind.FADING) {
			level.scheduleTick(pos, CrtConsole.RIFT, FADING_TICKS);
		}
		level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.BLOCKS, 1, 0.6F);
	}

	/** Where a rift leads that someone opens by hand: in, or out if they sneak; the other way if only there is a world to go to. */
	static boolean chooseOutward(boolean sneaking) {
		RiftGate gate = RiftGate.Holder.gate;
		return gate != null && gate.isOpen(true) && (sneaking || !gate.isOpen(false));
	}

	static void close(ServerLevel level, BlockPos pos) {
		level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (entity instanceof ServerPlayer player) {
			RiftTravel.touch(player, state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below(), state.getValue(OUTWARD));
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(KIND) == Kind.FADING && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
			close(level, pos);
		}
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos above = context.getClickedPos().above();
		return context.getLevel().getBlockState(above).canBeReplaced(context) ? defaultBlockState().setValue(OUTWARD, chooseOutward(context.isSecondaryUseActive())) : null;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
		level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_ALL);
	}

	/** One half does not stay without the other. */
	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side,
			BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
		Direction other = state.getValue(HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
		return side == other && !neighbour.is(this) ? Blocks.AIR.defaultBlockState() : state;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		// The one draws sparks in, the other sprays them out.
		double speed = state.getValue(OUTWARD) ? 0.04 : 0.4;
		for (int i = 0; i < (state.getValue(OUTWARD) ? 1 : 2); i++) {
			level.addParticle(state.getValue(OUTWARD) ? ParticleTypes.END_ROD : ParticleTypes.PORTAL, pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(),
				random.nextGaussian() * speed, random.nextGaussian() * speed, random.nextGaussian() * speed);
		}
		if (random.nextInt(60) == 0 && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
			level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 0.4F, 0.7F, false);
		}
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HALF, KIND, OUTWARD);
	}
}
