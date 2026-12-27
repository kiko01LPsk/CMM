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

/** The "Záznam painting" (2 blocks wide, 1 high) from the film project Záznam. Registers itself and shows up in the CMM tab. */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ZaznamPainting {

    private static final List<Item> ITEMS = new ArrayList<>();

    private ZaznamPainting() {}

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.PAINTING_VARIANTS, helper ->
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "zaznam_1"), new PaintingVariant(32, 16))); // 2 wide x 1 high
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            ResourceLocation variant = new ResourceLocation(KikoMod.MOD_ID, "zaznam_1");
            Item item = new KikoPaintingItem(variant, new Item.Properties()) {
                @Override
                public Component getName(ItemStack stack) {
                    return Component.literal("Záznam painting");
                }
            };
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "painting_zaznam_1"), item);
            ITEMS.add(item);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey())) {
            // replaced by the plan "Záznam" (new style); the old painting stays registered so placed ones keep working
        }
    }
}
