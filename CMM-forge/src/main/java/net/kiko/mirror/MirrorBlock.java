package net.kiko.mirror;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** A mirror for the wall (click the side of a block). Right-click it to choose who shows up in it. */
public class MirrorBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final VoxelShape S_SOUTH = Block.box(0, 0, 0, 16, 16, 2);
    private static final VoxelShape S_WEST = Block.box(14, 0, 0, 16, 16, 16);
    private static final VoxelShape S_NORTH = Block.box(0, 0, 14, 16, 16, 16);
    private static final VoxelShape S_EAST = Block.box(0, 0, 0, 2, 16, 16);

    /** Which neighbours (on the same wall, facing the same way) this mirror is joined to; joined edges lose their frame. */
    private static final java.util.Map<Direction, BooleanProperty> JOIN = java.util.Map.of(
            Direction.NORTH, BlockStateProperties.NORTH, Direction.EAST, BlockStateProperties.EAST,
            Direction.SOUTH, BlockStateProperties.SOUTH, Direction.WEST, BlockStateProperties.WEST,
            Direction.UP, BlockStateProperties.UP, Direction.DOWN, BlockStateProperties.DOWN);

    public MirrorBlock(Properties properties) {
        super(properties);
        BlockState st = stateDefinition.any().setValue(FACING, Direction.SOUTH);
        for (BooleanProperty p : JOIN.values()) st = st.setValue(p, false);
        registerDefaultState(st);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
        for (BooleanProperty p : JOIN.values()) builder.add(p);
    }

    /** Looking at the mirror from the front, the world direction that points to the right. */
    public static Direction rightOf(Direction facing) {
        return switch (facing) {
            case SOUTH -> Direction.EAST;
            case WEST -> Direction.SOUTH;
            case NORTH -> Direction.WEST;
            default -> Direction.NORTH;
        };
    }

    private static boolean joinsTo(BlockState me, BlockState other) {
        return other.getBlock() instanceof MirrorBlock && other.getValue(FACING) == me.getValue(FACING);
    }

    /** All mirrors joined to this one (same wall, same side), this one included. */
    public static java.util.List<BlockPos> group(BlockGetter level, BlockPos start) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        BlockState first = level.getBlockState(start);
        if (!(first.getBlock() instanceof MirrorBlock)) { out.add(start); return out; }
        Direction f = first.getValue(FACING);
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && out.size() < 64) {
            BlockPos at = queue.poll();
            out.add(at);
            for (Direction d : Direction.values()) {
                if (d.getAxis() == f.getAxis()) continue;
                BlockPos next = at.relative(d);
                if (seen.contains(next)) continue;
                BlockState st = level.getBlockState(next);
                if (st.getBlock() instanceof MirrorBlock && st.getValue(FACING) == f) { seen.add(next); queue.add(next); }
            }
        }
        return out;
    }

    /** FACING is the way the mirror looks (away from the wall). */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        if (face.getAxis() == Direction.Axis.Y) return null;
        BlockState st = defaultBlockState().setValue(FACING, face);
        for (Direction d : Direction.values()) {
            if (d.getAxis() == face.getAxis()) continue;
            st = st.setValue(JOIN.get(d), joinsTo(st, ctx.getLevel().getBlockState(ctx.getClickedPos().relative(d))));
        }
        return st.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? st : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos behind = pos.relative(facing.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof MirrorBlockEntity me)) return;
        for (BlockPos g : group(level, pos)) {
            if (!g.equals(pos) && level.getBlockEntity(g) instanceof MirrorBlockEntity other) {
                me.set(other.showPlayers(), other.showOthers(), other.showRoom());
                break;
            }
        }
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
        if (dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        if (dir.getAxis() != state.getValue(FACING).getAxis()) return state.setValue(JOIN.get(dir), joinsTo(state, neighbor));
        return state;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case WEST -> S_WEST;
            case NORTH -> S_NORTH;
            case EAST -> S_EAST;
            default -> S_SOUTH;
        };
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MirrorBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.kiko.client.mirror.MirrorClient.open(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Mirror");
    }
}
