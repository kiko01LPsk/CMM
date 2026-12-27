package net.kiko.client.photoframe;

import net.kiko.KikoMod;
import net.kiko.photoframe.PhotoFrame;
import net.kiko.photoframe.PhotoFrameBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side of the photo frame: opening its window and registering the picture renderer. */
public final class PhotoFrameClient {

    private PhotoFrameClient() {}

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof PhotoFrameBlockEntity) {
            mc.setScreen(new PhotoFrameScreen(pos));
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup {
        @SubscribeEvent
        public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(PhotoFrame.blockEntityType(), PhotoFrameRenderer::new);
        }
    }
}
