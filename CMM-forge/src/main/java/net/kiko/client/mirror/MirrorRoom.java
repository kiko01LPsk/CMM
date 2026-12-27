package net.kiko.client.mirror;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.kiko.KikoMod;
import net.kiko.mirror.MirrorBlock;
import net.kiko.mirror.MirrorBlockEntity;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.file.Files;

/**
 * Real reflection of the room: once per frame the world is drawn a second time, from where the mirror's reflection of the
 * player's eye would be, into a texture. The mirror block then shows that texture.
 * Only the nearest mirror in front of the player gets this, and only without a shader pack and without "Fabulous" graphics.
 * Any error switches it off for the rest of the session (mirrors then fall back to showing creatures only).
 */
public final class MirrorRoom {

    private static final double RANGE = 20.0D;
    private static final float SCALE = 0.5F;
    private static final int GRID = 8;

    private static TextureTarget target;
    private static MirrorCamera camera;
    private static boolean inner;
    private static boolean broken;
    private static boolean killChecked;
    private static boolean killed;
    private static boolean fresh;
    private static MirrorBlockEntity active;
    private static final Matrix4f VP = new Matrix4f();
    private static Vec3 vcam = Vec3.ZERO;
    private static long lastShaderCheck;
    private static boolean shaders;

    private MirrorRoom() {}

    public static boolean isInner() { return inner; }

    public static boolean has(MirrorBlockEntity be) { return fresh && !inner && active == be && target != null; }

    /** Why the room reflection is not available right now (null = it is). */
    private static boolean allowed(Minecraft mc) {
        if (broken) return false;
        if (!killChecked) {
            killChecked = true;
            try { killed = Files.exists(FMLPaths.GAMEDIR.get().resolve("kiko_mirror_room_off.txt")); } catch (Throwable ignored) {}
        }
        if (killed) return false;
        if (mc.options.graphicsMode().get() == GraphicsStatus.FABULOUS) return false;
        long now = System.currentTimeMillis();
        if (now - lastShaderCheck > 1000L) {
            lastShaderCheck = now;
            shaders = false;
            for (String cn : new String[]{"net.irisshaders.iris.api.v0.IrisApi", "net.coderbot.iris.apiimpl.IrisApiV0Impl"}) {
                try {
                    Class<?> c = Class.forName(cn);
                    Object inst = c.getMethod("getInstance").invoke(null);
                    shaders = (Boolean) c.getMethod("isShaderPackInUse").invoke(inst);
                    break;
                } catch (Throwable ignored) {}
            }
        }
        return !shaders;
    }

    private static void frame(float partial) {
        fresh = false;
        active = null;
        if (inner || MirrorBlockEntity.CLIENT.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !allowed(mc)) return;
        Camera main = mc.gameRenderer.getMainCamera();
        Vec3 cp = main.getPosition();
        Vector3f look = main.getLookVector();

        MirrorBlockEntity best = null;
        double bestD = RANGE * RANGE;
        for (MirrorBlockEntity be : MirrorBlockEntity.CLIENT) {
            if (be.isRemoved() || be.getLevel() != mc.level || !be.showRoom()) continue;
            if (!(be.getBlockState().getBlock() instanceof MirrorBlock)) continue;
            Direction f = be.getBlockState().getValue(MirrorBlock.FACING);
            Vec3 c = Vec3.atCenterOf(be.getBlockPos());
            Vec3 n = new Vec3(f.getStepX(), 0, f.getStepZ());
            Vec3 p0 = c.add(n.scale(-0.5D + 1.0D / 16.0D));
            if (cp.subtract(p0).dot(n) <= 0.05D) continue;
            Vec3 d = c.subtract(cp);
            double dist = d.lengthSqr();
            if (dist >= bestD) continue;
            Vec3 dn = d.normalize();
            if (dn.x * look.x() + dn.y * look.y() + dn.z * look.z() < 0.3D) continue;
            best = be;
            bestD = dist;
        }
        if (best == null) return;
        try {
            render(mc, main, best, partial);
        } catch (Throwable t) {
            broken = true;
            fresh = false;
            KikoMod.LOGGER.warn("[kiko] mirror room reflection switched off after an error", t);
        }
    }

    private static void render(Minecraft mc, Camera main, MirrorBlockEntity be, float partial) {
        Direction f = be.getBlockState().getValue(MirrorBlock.FACING);
        Vec3 n = new Vec3(f.getStepX(), 0, f.getStepZ());
        Vec3 c = Vec3.atCenterOf(be.getBlockPos());
        Vec3 p0 = c.add(n.scale(-0.5D + 1.0D / 16.0D));
        Vec3 cp = main.getPosition();
        Vec3 c2 = cp.subtract(n.scale(2.0D * cp.subtract(p0).dot(n))); // the eye, mirrored

        float yaw = main.getYRot();
        float pitch = main.getXRot();
        float vyaw = f.getAxis() == Direction.Axis.Z ? 180.0F - yaw : -yaw;

        int w = Math.max(320, (int) (mc.getWindow().getWidth() * SCALE));
        int h = Math.max(180, (int) (mc.getWindow().getHeight() * SCALE));
        if (target == null) {
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setFilterMode(9729);
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
        }
        if (camera == null) camera = new MirrorCamera();
        camera.place(mc.level, mc.player, c2, vyaw, pitch, partial);

        PoseStack ps = new PoseStack();
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.mulPose(Axis.YP.rotationDegrees(vyaw + 180.0F));
        Matrix4f view = new Matrix4f(ps.last().pose());

        float far = mc.gameRenderer.getDepthFar();
        Matrix4f proj = new Matrix4f().setPerspective((float) Math.toRadians(mc.options.fov().get()), (float) w / (float) h, 0.05F, far);
        // cut away everything between the mirrored eye and the mirror (the wall behind the mirror)
        Vector3f nv = view.transformDirection(new Vector3f((float) n.x, 0.0F, (float) n.z));
        float cw = (float) n.dot(c2.subtract(p0));
        oblique(proj, new Vector4f(nv.x, nv.y, nv.z, cw));

        Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSort = RenderSystem.getVertexSorting();
        Matrix3f savedInv = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        active = be;
        inner = true;
        try {
            target.setClearColor(0.55F, 0.7F, 0.95F, 1.0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(proj, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.setInverseViewRotationMatrix(new Matrix3f(ps.last().normal()).invert());
            mc.levelRenderer.prepareCullFrustum(ps, c2, proj);
            mc.levelRenderer.renderLevel(ps, partial, Util.getNanos(), false, camera, mc.gameRenderer, mc.gameRenderer.lightTexture(), proj);
            VP.set(proj).mul(view);
            vcam = c2;
            fresh = true;
        } finally {
            inner = false;
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setProjectionMatrix(savedProj, savedSort);
            RenderSystem.setInverseViewRotationMatrix(savedInv);
        }
    }

    /** Oblique near plane (E. Lengyel): the plane replaces the near plane, kept side is where the plane's value is positive. */
    private static void oblique(Matrix4f proj, Vector4f plane) {
        Vector4f q = new Vector4f(Math.signum(plane.x), Math.signum(plane.y), 1.0F, 1.0F);
        new Matrix4f(proj).invert().transform(q);
        Vector4f m4 = new Vector4f(proj.m03(), proj.m13(), proj.m23(), proj.m33());
        float s = 2.0F * m4.dot(q) / plane.dot(q);
        proj.m02(s * plane.x - m4.x);
        proj.m12(s * plane.y - m4.y);
        proj.m22(s * plane.z - m4.z);
        proj.m32(s * plane.w - m4.w);
    }

    /** Draws the reflection picture onto the mirror face (block-local coordinates through pose m). */
    static void draw(Matrix4f m, BlockPos bp, Direction f) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float x1 = 2.0F / 16.0F, x2 = 14.0F / 16.0F, y1 = 2.0F / 16.0F, y2 = 14.0F / 16.0F, z = 1.0F / 16.0F;
        float[] a = new float[2];
        for (int i = 0; i < GRID; i++) {
            for (int j = 0; j < GRID; j++) {
                float xa = x1 + (x2 - x1) * i / GRID, xb = x1 + (x2 - x1) * (i + 1) / GRID;
                float ya = y1 + (y2 - y1) * j / GRID, yb = y1 + (y2 - y1) * (j + 1) / GRID;
                corner(bb, m, bp, f, xa, ya, z, a);
                corner(bb, m, bp, f, xb, ya, z, a);
                corner(bb, m, bp, f, xb, yb, z, a);
                corner(bb, m, bp, f, xa, yb, z, a);
            }
        }
        BufferUploader.drawWithShader(bb.end());
    }

    private static void corner(BufferBuilder bb, Matrix4f m, BlockPos bp, Direction f, float lx, float ly, float lz, float[] out) {
        // block-local point -> world point (the model is turned about the block centre to face f)
        double wx = bp.getX() + 0.5D + f.getStepZ() * (lx - 0.5D) + f.getStepX() * (lz - 0.5D);
        double wy = bp.getY() + 0.5D + (ly - 0.5D);
        double wz = bp.getZ() + 0.5D - f.getStepX() * (lx - 0.5D) + f.getStepZ() * (lz - 0.5D);
        Vector4f p = new Vector4f((float) (wx - vcam.x), (float) (wy - vcam.y), (float) (wz - vcam.z), 1.0F);
        VP.transform(p);
        float w = Math.abs(p.w) < 1.0E-4F ? 1.0E-4F : p.w;
        out[0] = p.x / w * 0.5F + 0.5F;
        out[1] = p.y / w * 0.5F + 0.5F;
        bb.vertex(m, lx, ly, lz).uv(out[0], out[1]).color(0.94F, 0.96F, 1.0F, 1.0F).endVertex();
    }

    /** A camera for the mirrored eye. It counts as "third person" so the player's own body is drawn in the reflection. */
    private static final class MirrorCamera extends Camera {
        void place(BlockGetter level, Entity entity, Vec3 pos, float yaw, float pitch, float partial) {
            setup(level, entity, true, false, partial);
            setRotation(yaw, pitch);
            setPosition(pos);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent
        public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
            if (inner) return;
            frame((float) event.getPartialTick());
        }

        @SubscribeEvent
        public static void onLiving(RenderLivingEvent.Pre<?, ?> event) {
            if (!inner || active == null) return;
            boolean player = event.getEntity() instanceof Player;
            if (player ? !active.showPlayers() : !active.showOthers()) event.setCanceled(true);
        }
    }
}
