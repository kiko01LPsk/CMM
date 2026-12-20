package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Items from Violet's BioShock pack: a wrench, a sky hook, a cassette player, three plasmid bottles ("3D Invent")
 * and a med injector. They register themselves (so no other file needs a change) and show up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BioItems {

    /** A plain item with a fixed display name. */
    private static final class NamedItem extends Item {
        private final String name;

        NamedItem(Properties properties, String name) {
            super(properties);
            this.name = name;
        }

        @Override
        public Component getName(ItemStack stack) {
            return Component.literal(name);
        }
    }

    /** id -> item, in the order they appear in the tab. */
    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    /** id -> colour of the liquid (potion colours), for the plasmid bottles and the injector. */
    private static final Map<String, Integer> TINTS = new LinkedHashMap<>();

    private BioItems() {}

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            add(helper, "bio_wrench", "Wrench", 1, null);
            add(helper, "bio_sky_hook", "Sky Hook", 1, null);
            add(helper, "bio_cassette_player", "Cassette Player", 1, null);
            add(helper, "invent3d_kulovy_blesk", "3D Invent - Kulovy blesk", 16, 0x5A6C81);   // slowness colour
            add(helper, "invent3d_portal", "3D Invent - portal", 16, 0x932423);                // strength colour
            add(helper, "invent3d_zastaveni_casu", "3D Invent - Zastavení času", 16, 0x1F1FA1); // night vision colour
            add(helper, "bio_med_injector", "Med Injector", 16, 0xF82423);                   // healing colour
        });
    }

    private static void add(RegisterEvent.RegisterHelper<Item> helper, String id, String name, int stack, Integer tint) {
        Item item = new NamedItem(new Item.Properties().stacksTo(stack), name);
        helper.register(new ResourceLocation(KikoMod.MOD_ID, id), item);
        ITEMS.put(id, item);
        if (tint != null) TINTS.put(id, tint);
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey())) {
            ITEMS.values().forEach(event::accept);
        }
    }

    /** The coloured liquid of the bottles and the injector. */
    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Colors {
        @SubscribeEvent
        public static void onColors(RegisterColorHandlersEvent.Item event) {
            TINTS.forEach((id, color) -> {
                Item item = ITEMS.get(id);
                if (item != null) event.register((stack, index) -> index == 0 ? color : 0xFFFFFF, item);
            });
        }
    }
}
