package net.kiko.photoframe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;

/**
 * A small photo frame: on a table (click the top of a block) or on a wall (click its side). Three shapes: portrait, landscape and
 * square. Right-click the frame to change the shape or to put in a picture.
 */
public class PhotoFrameBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final IntegerProperty SHAPE = IntegerProperty.create("shape", 0, 2);
    public static final BooleanProperty WALL = BooleanProperty.create("wall");

    public static final String[] SHAPE_NAMES = {"Portrait", "Landscape", "Square"};

    /** Picture area (x1, y1, x2, y2 in 1/16 blocks) with the frame looking south, for [wall ? 0 : 1][shape]. */
    public static final float[][][] PICTURE = {
            {{5, 4, 11, 12}, {4, 5, 12, 11}, {4, 4, 12, 12}},
            {{5, 2.5F, 11, 10.5F}, {4, 2.5F, 12, 8.5F}, {4, 2.5F, 12, 10.5F}}
    };
    /** Depth of the picture plane (1/16 blocks) for [wall ? 0 : 1]. */
    public static final float[] PICTURE_Z = {0.4F, 6.9F};

    // outer size of the frame, same order
    private static final float[][][] OUTER = {
            {{4, 3, 12, 13}, {3, 4, 13, 12}, {3, 3, 13, 13}},
            {{4, 0, 12, 11.5F}, {3, 0, 13, 9.5F}, {3, 0, 13, 11.5F}}
    };

    public PhotoFrameBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(SHAPE, 0).setValue(WALL, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHAPE, WALL);
    }

    public static int shapeOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : Math.max(0, Math.min(2, tag.getInt("Shape")));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        if (face == Direction.DOWN) return null;
        BlockState st = defaultBlockState().setValue(SHAPE, shapeOf(ctx.getItemInHand()));
        if (face == Direction.UP) {
            st = st.setValue(WALL, false).setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        } else {
            st = st.setValue(WALL, true).setValue(FACING, face);
        }
        return st.canSurvive(ctx.getLevel(), ctx.getClickedPos()) ? st : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(WALL)) {
            Direction facing = state.getValue(FACING);
            BlockPos behind = pos.relative(facing.getOpposite());
            return level.getBlockState(behind).isFaceSturdy(level, behind, facing);
        }
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
        if (!state.canSurvive(level, pos)) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        return state;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int w = state.getValue(WALL) ? 0 : 1;
        float[] o = OUTER[w][state.getValue(SHAPE)];
        float z1 = w == 0 ? 0.0F : 5.0F;
        float z2 = w == 0 ? 1.0F : 9.0F;
        // rotate the south-facing box around the centre of the block
        float[] c = {o[0], z1, o[2], z2};
        float[] a = rotate(c[0] - 8, c[1] - 8, state.getValue(FACING));
        float[] b = rotate(c[2] - 8, c[3] - 8, state.getValue(FACING));
        return Shapes.create(new AABB(
                (Math.min(a[0], b[0]) + 8) / 16.0D, o[1] / 16.0D, (Math.min(a[1], b[1]) + 8) / 16.0D,
                (Math.max(a[0], b[0]) + 8) / 16.0D, o[3] / 16.0D, (Math.max(a[1], b[1]) + 8) / 16.0D));
    }

    /** Clockwise (seen from above) turn of a point around the block centre, like a blockstate "y" rotation; south = 0. */
    private static float[] rotate(float u, float v, Direction facing) {
        return switch (facing) {
            case WEST -> new float[]{-v, u};
            case NORTH -> new float[]{-u, -v};
            case EAST -> new float[]{v, -u};
            default -> new float[]{u, v};
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(WALL) ? Shapes.empty() : getShape(state, level, pos, ctx);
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
        return new PhotoFrameBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.kiko.client.photoframe.PhotoFrameClient.open(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        CompoundTag tag = stack.getTag();
        if (tag != null && !level.isClientSide && level.getBlockEntity(pos) instanceof PhotoFrameBlockEntity be) {
            be.setPhoto(tag.getString("Photo"));
        }
    }

    /** The frame drops as itself, keeping its shape and its picture. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        String photo = be instanceof PhotoFrameBlockEntity f ? f.getPhoto() : "";
        return List.of(PhotoFrame.stack(state.getValue(SHAPE), photo));
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        BlockEntity be = level.getBlockEntity(pos);
        return PhotoFrame.stack(state.getValue(SHAPE), be instanceof PhotoFrameBlockEntity f ? f.getPhoto() : "");
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Photo frame");
    }
}
