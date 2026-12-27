package net.kiko.block;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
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
 * The opposite of a light block: an invisible block you can walk through that lets no light pass, so the place where it
 * stands (and what lies behind it, away from the light) stays dark. While you hold it, little markers show where
 * the shadow blocks are. It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ShadowBlock extends Block {

    private static Block block;
    private static Item item;

    public ShadowBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.block(); // so it can be pointed at and broken
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty(); // walk straight through
    }

    @Override
    public VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.empty();
    }

    /** No light passes (15 = like stone). Not marked with @Override on purpose: the light engine reads this value. */
    @SuppressWarnings("deprecation")
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return 15;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.isClientSide) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (isShadowItem(mc.player.getMainHandItem()) || isShadowItem(mc.player.getOffhandItem())) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK_MARKER, state), pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static boolean isShadowItem(ItemStack stack) {
        return item != null && stack.is(item);
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getName() {
        return Component.literal("Shadow block");
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new ShadowBlock(BlockBehaviour.Properties.of().strength(0.0F).sound(SoundType.EMPTY).noOcclusion());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "shadow_block"), block);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            item = new BlockItem(block, new Item.Properties()) {
                @Override
                public Component getName(ItemStack stack) {
                    return Component.literal("Shadow block");
                }
            };
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "shadow_block"), item);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && item != null) event.accept(item);
    }
}
