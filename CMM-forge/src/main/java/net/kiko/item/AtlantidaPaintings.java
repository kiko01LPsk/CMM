package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Five "Atlantída painting" paintings (1x1, 1x2 and 2x2 blocks) with their painting items.
 * They register themselves (so ModPaintings / ModItems need no change) and show up in the CMM tab.
 * Textures: assets/kiko/textures/painting/atlantida_N.png, item icons: textures/item/painting_atlantida_N.png.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AtlantidaPaintings {

    private static final List<Item> ITEMS = new ArrayList<>();

    private AtlantidaPaintings() {}

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.PAINTING_VARIANTS, helper -> {
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "atlantida_1"), new PaintingVariant(16, 16)); // 1 x 1
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "atlantida_2"), new PaintingVariant(16, 32)); // 1 x 2
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "atlantida_3"), new PaintingVariant(32, 32)); // 2 x 2
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "atlantida_4"), new PaintingVariant(16, 16)); // 1 x 1
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "atlantida_5"), new PaintingVariant(16, 16)); // 1 x 1
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            for (int i = 1; i <= 5; i++) {
                ResourceLocation variant = new ResourceLocation(KikoMod.MOD_ID, "atlantida_" + i);
                Item item = new KikoPaintingItem(variant, new Item.Properties()) {
                    @Override
                    public Component getName(ItemStack stack) {
                        return Component.literal("Atlantída painting");
                    }
                };
                helper.register(new ResourceLocation(KikoMod.MOD_ID, "painting_atlantida_" + i), item);
                ITEMS.add(item);
            }
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey())) {
            ITEMS.forEach(item -> event.accept(item.getDefaultInstance()));
        }
    }
}
