package net.kiko.photoframe;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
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

/** Registers the photo frame (block, item and block entity). It shows up in the CMM tab. */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PhotoFrame {

    private static Block block;
    private static Item item;
    private static BlockEntityType<PhotoFrameBlockEntity> type;

    private PhotoFrame() {}

    static BlockEntityType<PhotoFrameBlockEntity> entityType() { return type; }

    public static BlockEntityType<PhotoFrameBlockEntity> blockEntityType() { return type; }

    /** The frame item with a shape and (optionally) the picture it carries. */
    static ItemStack stack(int shape, String photo) {
        ItemStack s = new ItemStack(item);
        CompoundTag tag = s.getOrCreateTag();
        tag.putInt("Shape", shape);
        if (photo != null && !photo.isEmpty()) tag.putString("Photo", photo);
        return s;
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            block = new PhotoFrameBlock(BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOD).noOcclusion());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "photo_frame"), block);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            item = new PhotoFrameItem(block, new Item.Properties());
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "photo_frame"), item);
        });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            type = BlockEntityType.Builder.of(PhotoFrameBlockEntity::new, block).build(null);
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "photo_frame"), type);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && item != null) {
            for (int i = 0; i < 3; i++) event.accept(stack(i, ""));
        }
    }
}
