package net.kiko.mirror;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/** Registers the wall mirror (block, item, block entity). It shows up in the CMM tab. */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Mirror {

    private static Block block;
    private static Item item;
    private static BlockEntityType<MirrorBlockEntity> type;

    private Mirror() {}

    static BlockEntityType<MirrorBlockEntity> entityType() { return type; }

    public static BlockEntityType<MirrorBlockEntity> blockEntityType() { return type; }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new MirrorBlock(BlockBehaviour.Properties.of().strength(0.4F).sound(SoundType.GLASS).noOcclusion());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "mirror"), block);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            item = new BlockItem(block, new Item.Properties()) {
                @Override
                public Component getName(ItemStack stack) { return Component.literal("Mirror"); }
            };
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "mirror"), item);
        });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            type = BlockEntityType.Builder.of(MirrorBlockEntity::new, block).build(null);
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "mirror"), type);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && item != null) event.accept(item);
    }
}
