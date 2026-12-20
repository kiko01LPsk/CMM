package net.kiko.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kiko.KikoMod;
import net.kiko.item.HeadphonesItem;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Draws the headphones on the head: the texture is laid out like the hat layer of a skin. */
public class HeadphonesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation TEXTURE = new ResourceLocation(KikoMod.MOD_ID, "textures/models/headphones.png");

    public HeadphonesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!HeadphonesItem.worn(player) || player.isInvisible()) return;
        var hat = getParentModel().hat;
        boolean was = hat.visible;
        hat.visible = true; // the headphones are drawn even if the skin's hat layer is switched off
        var consumer = buffer.getBuffer(RenderType.entityTranslucent(TEXTURE));
        hat.render(poseStack, consumer, light, LivingEntityRenderer.getOverlayCoords(player, 0.0F));
        hat.visible = was;
    }

    /** Adds the layer to both player skins without touching the other client files. */
    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Register {
        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new HeadphonesLayer(renderer));
            }
        }
    }
}
