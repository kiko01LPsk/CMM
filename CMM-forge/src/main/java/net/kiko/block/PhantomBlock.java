package net.kiko.block;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * A block that looks like any block you like but that you can walk straight through. Right-click it with a block in your hand
 * to make it look like that block (sneak-click to place another block against it instead). It has no other effect:
 * no collision, no light blocking. It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class PhantomBlock extends Block implements EntityBlock {

    /** True once it has taken the look of a block (the renderer then draws that block; the plain ghost model is hidden). */
    public static final BooleanProperty SET = BooleanProperty.create("set");

    private static Block block;
    private static Item item;
    private static BlockEntityType<PhantomBlockEntity> type;

    public static BlockEntityType<PhantomBlockEntity> blockEntityType() { return type; }

    public PhantomBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SET, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SET);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(SET) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return Shapes.block(); }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return Shapes.empty(); }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1.0F; }

    @Override
    @SuppressWarnings("deprecation")
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (player.isShiftKeyDown() || !(held.getItem() instanceof BlockItem bi) || bi.getBlock() instanceof PhantomBlock) return InteractionResult.PASS;
        BlockState look = bi.getBlock().defaultBlockState();
        if (look.getRenderShape() != RenderShape.MODEL) return InteractionResult.PASS; // chests, air, ... cannot be copied
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PhantomBlockEntity be) {
            be.setLook(look);
            level.setBlock(pos, state.setValue(SET, true), 3);
            level.sendBlockUpdated(pos, state, state.setValue(SET, true), 3);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new PhantomBlockEntity(pos, state); }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() { return Component.literal("Phantom block"); }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new PhantomBlock(BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.STONE).noOcclusion()
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "phantom_block"), block);
        });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            type = BlockEntityType.Builder.of(PhantomBlockEntity::new, block).build(null);
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "phantom_block"), type);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            item = new BlockItem(block, new Item.Properties()) {
                @Override
                public Component getName(ItemStack stack) { return Component.literal("Phantom block"); }
            };
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "phantom_block"), item);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && item != null) event.accept(item);
    }
}
