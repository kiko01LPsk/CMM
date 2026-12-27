package net.kiko.client.mirror;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.kiko.KikoMod;
import net.kiko.mirror.MirrorBlock;
import net.kiko.mirror.MirrorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Draws the mirror: a silver surface, and in it the reflection of creatures standing in front of it.
 * The reflection is the real model drawn again, flipped across the mirror, and cut to the mirror's shape with the stencil buffer.
 * (The world itself is not reflected, only creatures.) If anything goes wrong the reflection switches itself off and the mirror stays silver.
 */
public class MirrorRenderer implements BlockEntityRenderer<MirrorBlockEntity> {

    private static final float RANGE = 12.0F;
    private static boolean stencilTried;
    private static boolean stencilOk;
    private static boolean broken;

    public MirrorRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static boolean stencil() {
        if (!stencilTried) {
            stencilTried = true;
            try {
                var target = Minecraft.getInstance().getMainRenderTarget();
                Method enable = target.getClass().getMethod("enableStencil");
                enable.invoke(target);
                Method is = target.getClass().getMethod("isStencilEnabled");
                stencilOk = (Boolean) is.invoke(target);
            } catch (Throwable t) {
                stencilOk = false;
            }
            if (!stencilOk) KikoMod.LOGGER.warn("[kiko] mirror: no stencil buffer, mirrors will not show reflections");
        }
        return stencilOk;
    }

    @Override
    public void render(MirrorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        if (!(state.getBlock() instanceof MirrorBlock)) return;
        Direction facing = state.getValue(MirrorBlock.FACING);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var bp = be.getBlockPos();
        Vec3 n = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        Vec3 center = new Vec3(bp.getX() + 0.5D, bp.getY() + 0.5D, bp.getZ() + 0.5D);
        Vec3 p0 = center.add(n.scale(-0.5D + 1.0D / 16.0D)); // the mirror surface
        if (cam.subtract(p0).dot(n) <= 0.0D) return; // seen from behind

        pose.pushPose();
        pose.translate(0.5D, 0.0D, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(-0.5D, 0.0D, -0.5D);
        Matrix4f m = new Matrix4f(pose.last().pose());
        pose.popPose();

        float b = Math.max(LightTexture.block(light), LightTexture.sky(light)) / 15.0F;
        float k = 0.5F + 0.5F * b;
        float x1 = 2.0F / 16.0F, x2 = 14.0F / 16.0F, y1 = 2.0F / 16.0F, y2 = 14.0F / 16.0F, z = 1.0F / 16.0F;

        try {
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            if (MirrorRoom.has(be)) { // the real reflection of the room
                MirrorRoom.draw(m, bp, facing);
                return;
            }
            // 1) the silver surface
            quad(m, x1, y1, x2, y2, z, 0.74F * k, 0.78F * k, 0.82F * k, true);
            if (MirrorRoom.isInner()) return; // a mirror seen inside another mirror: just silver

            if (broken || !stencil()) return;
            List<LivingEntity> targets = mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RANGE), e -> {
                if (e.isInvisible() || e.isSpectator()) return false;
                if (e.position().subtract(p0).dot(n) < 0.05D) return false; // behind the mirror
                return e instanceof Player ? be.showPlayers() : be.showOthers();
            });
            if (targets.isEmpty()) return;

            GL11.glEnable(GL11.GL_STENCIL_TEST);
            GL11.glStencilMask(0xFF);
            GL11.glClearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
            // 2) mark where the mirror really is on the screen (nothing in front of it)
            GL11.glStencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);
            quad(m, x1, y1, x2, y2, z, 0, 0, 0, false);
            // 3) inside the marked area, push the depth to the far plane so things behind the wall can be drawn there
            GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            GL11.glDepthRange(1.0D, 1.0D);
            quad(m, x1, y1, x2, y2, z, 0, 0, 0, false);
            GL11.glDepthRange(0.0D, 1.0D);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.colorMask(true, true, true, true);
            // 4) the reflections, only inside the marked area
            drawReflections(mc, pose, targets, p0, n, bp, partialTick);
            // 5) put the mirror's own depth back, so shader packs (which shade from the depth buffer) still see a solid mirror
            GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            quad(m, x1, y1, x2, y2, z, 0, 0, 0, false);
        } catch (Throwable t) {
            broken = true;
            KikoMod.LOGGER.warn("[kiko] mirror reflections switched off after an error", t);
        } finally {
            GL11.glDepthRange(0.0D, 1.0D);
            GL11.glFrontFace(GL11.GL_CCW);
            GL11.glStencilMask(0xFF);
            GL11.glDisable(GL11.GL_STENCIL_TEST);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
        }
    }

    private static void quad(Matrix4f m, float x1, float y1, float x2, float y2, float z, float r, float g, float bl, boolean color) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(m, x1, y1, z).color(r, g, bl, 1.0F).endVertex();
        bb.vertex(m, x2, y1, z).color(r, g, bl, 1.0F).endVertex();
        bb.vertex(m, x2, y2, z).color(r, g, bl, 1.0F).endVertex();
        bb.vertex(m, x1, y2, z).color(r, g, bl, 1.0F).endVertex();
        BufferUploader.drawWithShader(bb.end());
    }

    private static void drawReflections(Minecraft mc, PoseStack pose, List<LivingEntity> targets, Vec3 p0, Vec3 n,
                                        net.minecraft.core.BlockPos bp, float partialTick) {
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        GL11.glFrontFace(GL11.GL_CW); // a mirrored model has its triangles the other way round
        var source = MultiBufferSource.immediate(new BufferBuilder(2048));
        try {
            // reflection across the plane through p0 with normal n:  p' = p - 2((p - p0).n) n
            double c = 2.0D * p0.dot(n);
            for (LivingEntity e : targets) {
                double x = net.minecraft.util.Mth.lerp(partialTick, e.xOld, e.getX());
                double y = net.minecraft.util.Mth.lerp(partialTick, e.yOld, e.getY());
                double zz = net.minecraft.util.Mth.lerp(partialTick, e.zOld, e.getZ());
                float yaw = net.minecraft.util.Mth.lerp(partialTick, e.yRotO, e.getYRot());
                pose.pushPose();
                // pose is  View * T(block - camera);  the entity is drawn at its world position, after a reflection
                pose.translate(n.x * c - bp.getX(), n.y * c - bp.getY(), n.z * c - bp.getZ());
                pose.scale(n.x != 0 ? -1.0F : 1.0F, 1.0F, n.z != 0 ? -1.0F : 1.0F);
                int light = dispatcher.getRenderer(e).getPackedLightCoords(e, partialTick);
                dispatcher.render(e, x, y, zz, yaw, partialTick, pose, source, light);
                pose.popPose();
            }
            source.endBatch();
        } finally {
            GL11.glFrontFace(GL11.GL_CCW);
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(hitboxes);
        }
    }
}
