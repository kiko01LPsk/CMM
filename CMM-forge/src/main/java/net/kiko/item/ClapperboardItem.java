package net.kiko.item;

import net.kiko.KikoMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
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
 * A movie clapperboard. Right-click opens it (the clapper stick lifts) and right-click again closes it with a clap.
 * The open model is chosen with CustomModelData 1 in the item tag. It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ClapperboardItem extends Item {

    public static Item ITEM;
    private static final SoundEvent CLAP = SoundEvent.createVariableRangeEvent(new ResourceLocation(KikoMod.MOD_ID, "clapperboard_clap"));

    public ClapperboardItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Clapperboard");
    }

    public static boolean isOpen(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getInt("CustomModelData") == 1;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean wasOpen = isOpen(stack);
        stack.getOrCreateTag().putInt("CustomModelData", wasOpen ? 0 : 1);
        if (!level.isClientSide) {
            if (wasOpen) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), CLAP, SoundSource.PLAYERS, 1.0F, 1.0F);
            } else {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.5F, 1.6F);
            }
        }
        player.getCooldowns().addCooldown(this, 6);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Opening and closing only changes the model: no lifting-the-item animation each time. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            ITEM = new ClapperboardItem(new Item.Properties().stacksTo(1));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "clapperboard"), ITEM);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && ITEM != null) event.accept(ITEM);
    }
}
