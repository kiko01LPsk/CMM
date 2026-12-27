package net.kiko.client.plan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.kiko.plan.PlanBlock;
import net.kiko.plan.PlanBlockEntity;
import net.kiko.plan.Plans;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws a plan as one flat picture straight from its PNG (not from the block atlas), so it keeps its full resolution. */
public class PlanRenderer implements BlockEntityRenderer<PlanBlockEntity> {

    public PlanRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(PlanBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Plans.Def d = Plans.def(be.plan());
        if (d == null) return;
        BlockState st = be.getBlockState();
        if (!(st.getBlock() instanceof PlanBlock)) return;
        Direction f = st.getValue(PlanBlock.FACING);
        Direction rot = st.getValue(PlanBlock.ROT);

        float half = 0.5F * d.size();
        float hw = half, hh = half;
        if (d.width() >= d.height()) hh = half * d.height() / d.width(); else hw = half * d.width() / d.height();

        pose.pushPose();
        pose.translate(0.5D, 0.5D, 0.5D);
        // local +Z = the way the picture faces, local +Y = the top of the picture
        if (f == Direction.UP) {
            pose.mulPose(Axis.YP.rotationDegrees(180.0F - rot.toYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        } else if (f == Direction.DOWN) {
            pose.mulPose(Axis.YP.rotationDegrees(-rot.toYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
        }
        pose.mulPose(Axis.ZP.rotationDegrees(-90.0F * st.getValue(PlanBlock.SPIN))); // turned by right-clicking
        ResourceLocation tex = new ResourceLocation("kiko", "textures/plan/" + d.id() + ".png");
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(tex));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float z = -0.5F + 0.006F;
        vertex(vc, m, n, -hw, -hh, z, 0, 1, light);
        vertex(vc, m, n, hw, -hh, z, 1, 1, light);
        vertex(vc, m, n, hw, hh, z, 1, 0, light);
        vertex(vc, m, n, -hw, hh, z, 0, 0, light);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, int light) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
    }
}
