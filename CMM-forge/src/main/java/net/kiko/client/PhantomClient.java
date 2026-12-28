package net.kiko.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kiko.KikoMod;
import net.kiko.block.PhantomBlock;
import net.kiko.block.PhantomBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Draws a phantom block as the block it has copied. */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class PhantomClient implements BlockEntityRenderer<PhantomBlockEntity> {

    public PhantomClient(BlockEntityRendererProvider.Context ctx) {}

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PhantomBlock.blockEntityType(), PhantomClient::new);
    }

    @Override
    public void render(PhantomBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState look = be.look();
        if (look == null || look.getRenderShape() != RenderShape.MODEL) return;
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(look, pose, buffers, light, overlay);
    }
}
