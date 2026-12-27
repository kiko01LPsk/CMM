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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;

/** Gives a short redstone signal when a wireless button with the same number is pressed. */
public class WirelessReceiverBlock extends Block implements EntityBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** How long the signal lasts, in ticks. */
    public static final int PULSE = 15;

    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 5.0, 13.0);

    public WirelessReceiverBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WirelessBlockEntity(pos, state);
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

    /** Sends a pulse to every loaded receiver on this number; returns how many were reached. */
    public static int sendSignal(ServerLevel level, int channel) {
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
            receiver.pulse(level, p, st);
            reached++;
        }
        return reached;
    }

    private void pulse(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, true), 3);
            notifyAround(level, pos);
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.3F, 1.2F);
        }
        level.scheduleTick(pos, this, PULSE);
    }

    private void notifyAround(Level level, BlockPos pos) {
        level.updateNeighborsAt(pos, this);
        for (Direction d : Direction.values()) level.updateNeighborsAt(pos.relative(d), this);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, false), 3);
            notifyAround(level, pos);
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.3F, 1.0F);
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
            if (state.getValue(POWERED)) notifyAround(level, pos);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Wireless receiver");
    }
}
