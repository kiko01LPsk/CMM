package net.kiko.client.photoframe;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.kiko.photoframe.PhotoFrameBlock;
import net.kiko.photoframe.PhotoFrameBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;

/** Draws the picture on the front of a photo frame (cropped to fill the opening, never stretched). */
public class PhotoFrameRenderer implements BlockEntityRenderer<PhotoFrameBlockEntity> {

    private static final net.minecraft.resources.ResourceLocation WHITE = new net.minecraft.resources.ResourceLocation("minecraft", "textures/misc/white.png");

    public PhotoFrameRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PhotoFrameBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        String hash = be.getPhoto();
        if (hash.isEmpty()) return;
        PhotoCache.Photo photo = PhotoCache.get(hash);
        if (photo == null) return;
        var state = be.getBlockState();
        int w = state.getValue(PhotoFrameBlock.WALL) ? 0 : 1;
        float[] r = PhotoFrameBlock.PICTURE[w][state.getValue(PhotoFrameBlock.SHAPE)];
        float z = (PhotoFrameBlock.PICTURE_Z[w] + 0.04F) / 16.0F;
        float x1 = r[0] / 16.0F, y1 = r[1] / 16.0F, x2 = r[2] / 16.0F, y2 = r[3] / 16.0F;

        // crop the picture so it fills the opening
        float opening = (r[2] - r[0]) / (r[3] - r[1]);
        float image = (float) photo.width() / photo.height();
        float u0 = 0, u1 = 1, v0 = 0, v1 = 1;
        if (image > opening) { float k = opening / image; u0 = (1 - k) / 2; u1 = 1 - u0; }
        else { float k = image / opening; v0 = (1 - k) / 2; v1 = 1 - v0; }

        Direction facing = state.getValue(PhotoFrameBlock.FACING);
        pose.pushPose();
        pose.translate(0.5D, 0.0D, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(-0.5D, 0.0D, -0.5D);
        var m = pose.last().pose();
        var n = pose.last().normal();
        // solid white or black behind the picture, for pictures with transparent parts
        int bg = be.isBlackBackground() ? 0 : 255;
        VertexConsumer back = buffers.getBuffer(RenderType.entitySolid(WHITE));
        float zb = z - 0.0004F;
        back.vertex(m, x1, y1, zb).color(bg, bg, bg, 255).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        back.vertex(m, x2, y1, zb).color(bg, bg, bg, 255).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        back.vertex(m, x2, y2, zb).color(bg, bg, bg, 255).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        back.vertex(m, x1, y2, zb).color(bg, bg, bg, 255).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(photo.texture()));
        // seen from the front: bottom-left, bottom-right, top-right, top-left
        vertex(vc, m, n, x1, y1, z, u0, v1, light);
        vertex(vc, m, n, x2, y1, z, u1, v1, light);
        vertex(vc, m, n, x2, y2, z, u1, v0, light);
        vertex(vc, m, n, x1, y2, z, u0, v0, light);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, org.joml.Matrix4f m, org.joml.Matrix3f n, float x, float y, float z, float u, float v, int light) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
    }
}
