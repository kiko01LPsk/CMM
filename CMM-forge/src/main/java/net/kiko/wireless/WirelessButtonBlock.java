package net.kiko.wireless;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A small rocker switch for a wall, floor or ceiling. It works like a lever: hit it to switch the channel on, hit it again to switch it off.
 * Every wireless receiver with the same number follows.
 */
public class WirelessButtonBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** Which way the switch points on a floor or ceiling (walls ignore it). */
    public static final DirectionProperty ROT = DirectionProperty.create("rot", Direction.Plane.HORIZONTAL);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public WirelessButtonBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(ROT, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ROT, POWERED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        Direction f = state.getValue(FACING);
        boolean sideways = f.getAxis() == Direction.Axis.Y && state.getValue(ROT).getAxis() == Direction.Axis.X;
        return sideways ? WirelessShapes.of(f, 3.5, 2.0, 3.0) : WirelessShapes.of(f, 2.0, 3.5, 3.0);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction f = state.getValue(FACING);
        BlockPos behind = pos.relative(f.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, f);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        BlockState st = defaultBlockState().setValue(FACING, face);
        if (face.getAxis() == Direction.Axis.Y) st = st.setValue(ROT, ctx.getHorizontalDirection());
        return st.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? st : null;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
        if (dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WirelessBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // the tuner is used on it, not the switch
        if (player.getItemInHand(hand).getItem() instanceof WirelessTunerItem) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
            int channel = be.getChannel();
            if (channel <= 0) {
                player.displayClientMessage(Component.literal("This switch is not paired. Use a Wireless tuner to give it a number."), true);
            } else {
                boolean on = !state.getValue(POWERED);
                level.setBlock(pos, state.setValue(POWERED, on), 3);
                WirelessRegistry.get(sl).setActive(channel, on);
                int hits = WirelessReceiverBlock.setSignal(sl, channel, on);
                level.playSound(null, pos, on ? SoundEvents.LEVER_CLICK : SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, on ? 0.6F : 0.5F);
                player.displayClientMessage(Component.literal("Channel " + channel + (on ? " on" : " off") + " (" + hits + " receiver" + (hits == 1 ? "" : "s") + " reached)"), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
            WirelessRegistry.get(sl).remove(false, pos, be.getChannel());
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Wireless switch");
    }
}
