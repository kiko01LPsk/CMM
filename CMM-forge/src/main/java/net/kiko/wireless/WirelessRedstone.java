package net.kiko.wireless;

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

/**
 * Wireless redstone: a Wireless button and a Wireless receiver, paired by a number you set with the Wireless tuner.
 * Any number of buttons and receivers can share one number. Everything registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WirelessRedstone {

    private static Block button, receiver;
    private static Item buttonItem, receiverItem, tuner;
    private static BlockEntityType<WirelessBlockEntity> type;

    private WirelessRedstone() {}

    static BlockEntityType<WirelessBlockEntity> entityType() { return type; }

    private static ResourceLocation id(String name) { return new ResourceLocation(KikoMod.MOD_ID, name); }

    private static Item blockItem(Block block, String name) {
        return new BlockItem(block, new Item.Properties()) {
            @Override
            public Component getName(ItemStack stack) { return Component.literal(name); }
        };
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            button = new WirelessButtonBlock(BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.STONE).noOcclusion());
            receiver = new WirelessReceiverBlock(BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.STONE).noOcclusion());
            helper.register(id("wireless_button"), button);
            helper.register(id("wireless_receiver"), receiver);
        });
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            buttonItem = blockItem(button, "Wireless button");
            receiverItem = blockItem(receiver, "Wireless receiver");
            tuner = new WirelessTunerItem(new Item.Properties().stacksTo(1));
            helper.register(id("wireless_button"), buttonItem);
            helper.register(id("wireless_receiver"), receiverItem);
            helper.register(id("wireless_tuner"), tuner);
        });
        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            type = BlockEntityType.Builder.of(WirelessBlockEntity::new, button, receiver).build(null);
            helper.register(id("wireless_device"), type);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && tuner != null) {
            event.accept(tuner);
            event.accept(buttonItem);
            event.accept(receiverItem);
        }
    }
}
