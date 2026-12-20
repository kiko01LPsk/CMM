package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * "Atlantída food": an edible item. It registers itself (nothing else in the mod has to change)
 * and shows up in the CMM creative tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class AtlantidaFood extends Item {

    public static final ResourceLocation ID = new ResourceLocation(KikoMod.MOD_ID, "atlantida_food");
    private static Item instance;

    public AtlantidaFood() {
        super(new Item.Properties().food(new FoodProperties.Builder().nutrition(6).saturationMod(0.8F).build()));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Atlantída food");
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            instance = new AtlantidaFood();
            helper.register(ID, instance);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<net.minecraft.world.item.CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (instance != null && tab.isPresent() && event.getTabKey().equals(tab.getKey())) {
            event.accept(instance);
        }
    }
}
