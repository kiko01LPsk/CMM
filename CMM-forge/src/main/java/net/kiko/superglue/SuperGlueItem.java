package net.kiko.superglue;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * Super glue: right-click a player with it to freeze them on the spot, right-click again to let them go.
 * Only kiko01LPsk can use it, plus anyone allowed with /superglue allow (see SuperGlue).
 * It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class SuperGlueItem extends Item {

    public static Item ITEM;

    public SuperGlueItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Super glue");
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof ServerPlayer victim)) return InteractionResult.PASS; // only the server acts, and only on players
        if (!SuperGlue.mayUse(user)) {
            user.displayClientMessage(Component.literal("Only kiko01LPsk (and players he allows) can use the super glue."), true);
            return InteractionResult.FAIL;
        }
        boolean frozen = SuperGlue.toggle(victim);
        user.displayClientMessage(Component.literal(victim.getGameProfile().getName() + (frozen ? " is stuck." : " is free.")), true);
        victim.displayClientMessage(Component.literal(frozen ? "You are stuck in super glue!" : "You are free again."), true);
        return InteractionResult.SUCCESS;
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            ITEM = new SuperGlueItem(new Item.Properties().stacksTo(1));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "super_glue"), ITEM);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && ITEM != null) event.accept(ITEM);
    }
}
