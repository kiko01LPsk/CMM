package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * Headphones, worn on the head (right-click to put on). While you wear them the walkman plays only for you;
 * without them everybody around hears it like a speaker. The item registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class HeadphonesItem extends Item implements Equipable {

    public static Item ITEM;

    public HeadphonesItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.HEAD;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Headphones");
    }

    /** True when this living entity has headphones on its head. */
    public static boolean worn(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof HeadphonesItem;
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            ITEM = new HeadphonesItem(new Item.Properties().stacksTo(1));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "headphones"), ITEM);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && ITEM != null) event.accept(ITEM);
    }
}
