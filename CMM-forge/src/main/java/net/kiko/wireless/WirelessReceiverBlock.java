package net.kiko.wireless;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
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

import java.util.ArrayList;

/** A tiny receiver for a wall, floor or ceiling. It gives redstone power while its channel is switched on. */
public class WirelessReceiverBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public WirelessReceiverBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return WirelessShapes.of(state.getValue(FACING), 2.0, 2.0, 4.5);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction f = state.getValue(FACING);
        BlockPos behind = pos.relative(f.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, f);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState st = defaultBlockState().setValue(FACING, ctx.getClickedFace());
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
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    public boolean isSignalSource(BlockState state) { return true; }

    @Override
    @SuppressWarnings("deprecation")
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    /** Switches every loaded receiver on this number on or off; returns how many were reached. */
    public static int setSignal(ServerLevel level, int channel, boolean on) {
        WirelessRegistry reg = WirelessRegistry.get(level);
        int reached = 0;
        for (long l : new ArrayList<>(reg.receivers(channel))) {
            BlockPos p = BlockPos.of(l);
            if (!level.isLoaded(p)) continue;
            BlockState st = level.getBlockState(p);
            if (!(st.getBlock() instanceof WirelessReceiverBlock receiver)) {
                reg.remove(true, p, channel); // it is gone
                continue;
            }
            receiver.apply(level, p, st, on);
            reached++;
        }
        return reached;
    }

    private void apply(ServerLevel level, BlockPos pos, BlockState state, boolean on) {
        if (state.getValue(POWERED) == on) return;
        level.setBlock(pos, state.setValue(POWERED, on), 3);
        level.updateNeighborsAt(pos, this);
        for (Direction d : Direction.values()) level.updateNeighborsAt(pos.relative(d), this);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, on ? 0.6F : 0.5F);
    }

    /** Follows the state of its channel (after placing, loading or being re-paired). */
    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
            int channel = be.getChannel();
            apply(level, pos, state, channel > 0 && WirelessRegistry.get(level).isActive(channel));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.getItemInHand(hand).getItem() instanceof WirelessTunerItem) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
            int channel = be.getChannel();
            player.displayClientMessage(Component.literal(channel > 0
                    ? "Wireless receiver on channel " + channel
                    : "This receiver is not paired. Use a Wireless tuner to give it a number."), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            if (level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
                WirelessRegistry.get(sl).remove(true, pos, be.getChannel());
            }
            if (state.getValue(POWERED)) {
                level.updateNeighborsAt(pos, this);
                for (Direction d : Direction.values()) level.updateNeighborsAt(pos.relative(d), this);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Wireless receiver");
    }
}
