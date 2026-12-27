package net.kiko.screen;

import net.kiko.KikoMod;
import net.kiko.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;

/**
 * A remote for monitors: right-click while looking straight at a screen to open its settings from a distance.
 * It only works when the first block in front of you is a monitor: anything in the way (a wall, glass, a block) stops it.
 * It registers itself and shows up in the CMM tab.
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class MonitorRemoteItem extends Item {

    public static Item ITEM;
    /** How far (in blocks) the remote reaches. */
    public static final double RANGE = 48.0D;

    public MonitorRemoteItem(Properties properties) {
        super(properties);
    }

    /** The monitor you are looking straight at, or null if something else is in front of you. Same answer on client and server. */
    public static BlockPos target(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof MonitorBlock ? hit.getBlockPos() : null;
    }

    public static boolean holding(Player player) {
        return player.getMainHandItem().getItem() instanceof MonitorRemoteItem || player.getOffhandItem().getItem() instanceof MonitorRemoteItem;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Monitor remote");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) {
            BlockPos target = target(player);
            if (target == null) {
                player.displayClientMessage(Component.literal("Point the remote straight at a screen. Nothing may be in the way."), true);
            } else {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> net.kiko.client.screen.MonitorClient.open(target));
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            ITEM = new MonitorRemoteItem(new Item.Properties().stacksTo(1));
            helper.register(new ResourceLocation(KikoMod.MOD_ID, "monitor_remote"), ITEM);
        });
    }

    @SubscribeEvent
    public static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        RegistryObject<CreativeModeTab> tab = ModItems.KIKO_GROUP;
        if (tab.isPresent() && event.getTabKey().equals(tab.getKey()) && ITEM != null) event.accept(ITEM);
    }
}
