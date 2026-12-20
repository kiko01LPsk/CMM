package net.kiko.client.stopwatch;

import net.kiko.KikoMod;
import net.kiko.stopwatch.StopwatchItem;
import net.kiko.stopwatch.StopwatchSpeed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client side of the stopwatch: the watch face (time of day) and opening the menu. */
public final class StopwatchClient {

    private StopwatchClient() {}

    public static void openScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.setScreen(new StopwatchScreen(StopwatchSpeed.currentOn(mc.player)));
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> ItemProperties.register(StopwatchItem.ITEM, new ResourceLocation(KikoMod.MOD_ID, "stopwatch_time"),
                    (stack, level, entity, seed) -> {
                        net.minecraft.world.level.Level world = level;
                        if (world == null && entity != null) world = entity.level();
                        if (world == null) world = Minecraft.getInstance().level;
                        if (world == null) return 0.0F;
                        // like the vanilla clock: 0 at noon; spins around in dimensions without a day
                        double t = world.dimensionType().natural()
                                ? world.getTimeOfDay(1.0F)
                                : (world.getGameTime() % 64L) / 64.0D;
                        return (float) (t - Math.floor(t));
                    }));
        }
    }
}
