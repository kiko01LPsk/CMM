package net.kiko.client.mirror;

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
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The mirror's reflection. The block itself draws the silver glass and the frame; this adds, cut to the glass with the stencil buffer:
 * the blocks within a 20 x 20 block area in front of the mirror, and the creatures near it, all drawn flipped across the glass.
 * Mirrors that touch each other (same wall) form one big mirror and are drawn together. Everything else is not drawn.
 * If anything goes wrong the reflection switches itself off and the mirror stays plain glass.
 */
public class MirrorRenderer implements BlockEntityRenderer<MirrorBlockEntity> {

    private static final float RANGE = 12.0F;      // creatures
    private static final int DEPTH = 20;           // blocks in front of the glass
    private static final int MAX_WIDTH = 21;       // blocks sideways
    private static final double MAX_VIEW = 32.0D;  // no reflection when you are further away than this

    private static boolean stencilTried;
    private static boolean stencilOk;
    private static boolean broken;
    /** group -> {partial tick, time} of the frame that already drew it */
    private static final Map<Long, double[]> CLAIMED = new HashMap<>();
    private static final java.util.Set<String> SAID = new java.util.HashSet<>();
    private static int errors;
    private static boolean blocksBroken;

    private static void say(String what) {
        if (SAID.add(what)) KikoMod.LOGGER.info("[kiko] mirror: {}", what);
    }
    private static Map<RenderType, BufferBuilder> blockBuffers;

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

    /** One mirror block of a group: where it is on the screen. */
    private record Piece(Matrix4f m, float x1, float y1, float x2, float y2) {}

    @Override
    public void render(MirrorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (broken) return;
        say("renderer active");
        var state = be.getBlockState();
        if (!(state.getBlock() instanceof MirrorBlock)) return;
        if (!be.showRoom() && !be.showPlayers() && !be.showOthers()) return;
        Direction facing = state.getValue(MirrorBlock.FACING);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        BlockPos bp = be.getBlockPos();
        Vec3 n = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        Vec3 center = new Vec3(bp.getX() + 0.5D, bp.getY() + 0.5D, bp.getZ() + 0.5D);
        Vec3 p0 = center.add(n.scale(-0.5D + 1.0D / 16.0D)); // the glass surface
        if (cam.subtract(p0).dot(n) <= 0.0D) return;          // seen from behind
        if (cam.distanceToSqr(center) > MAX_VIEW * MAX_VIEW) return;

        // a mirror group is drawn once per frame, by whichever of its blocks gets here first
        List<BlockPos> group = MirrorBlock.group(mc.level, bp);
        long key = Long.MAX_VALUE;
        for (BlockPos g : group) key = Math.min(key, g.asLong());
        double now = System.nanoTime() / 1.0E6D;
        double[] last = CLAIMED.get(key);
        if (last != null && last[0] == partialTick && now - last[1] < 4.0D) return; // another block of this group already drew it in this frame
        if (CLAIMED.size() > 256) CLAIMED.clear();
        CLAIMED.put(key, new double[]{partialTick, now});

        // every block of the group: its place on the screen and the part of it that is glass (no frame where it is joined)
        Direction right = MirrorBlock.rightOf(facing);
        List<Piece> pieces = new ArrayList<>();
        for (BlockPos g : group) {
            BlockState gs = mc.level.getBlockState(g);
            if (!(gs.getBlock() instanceof MirrorBlock)) continue;
            pose.pushPose();
            pose.translate(g.getX() - bp.getX(), g.getY() - bp.getY(), g.getZ() - bp.getZ());
            pose.translate(0.5D, 0.0D, 0.5D);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            pose.translate(-0.5D, 0.0D, -0.5D);
            Matrix4f m = new Matrix4f(pose.last().pose());
            pose.popPose();
            float x1 = gs.getValue(joinProp(right.getOpposite())) ? 0.0F : 2.0F / 16.0F;
            float x2 = gs.getValue(joinProp(right)) ? 1.0F : 14.0F / 16.0F;
            float y1 = gs.getValue(joinProp(Direction.DOWN)) ? 0.0F : 2.0F / 16.0F;
            float y2 = gs.getValue(joinProp(Direction.UP)) ? 1.0F : 14.0F / 16.0F;
            pieces.add(new Piece(m, x1, y1, x2, y2));
        }
        if (pieces.isEmpty()) return;

        List<LivingEntity> targets = new ArrayList<>();
        if (be.showPlayers() || be.showOthers()) {
            targets = mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RANGE), e -> {
                if (e.isInvisible() || e.isSpectator()) return false;
                if (e.position().subtract(p0).dot(n) < 0.05D) return false; // behind the mirror
                return e instanceof Player ? be.showPlayers() : be.showOthers();
            });
        }
        boolean blocks = be.showRoom();
        if (!blocks && targets.isEmpty()) return;
        if (!stencil()) { say("no stencil buffer"); return; }
        say("drawing a reflection (blocks " + blocks + ", creatures " + targets.size() + ", mirrors " + pieces.size() + ")");

        float z = 1.0F / 16.0F;
        try {
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_STENCIL_TEST);
            GL11.glStencilMask(0xFF);
            GL11.glClearStencil(0);
            GL11.glClear(GL11.GL_STENCIL_BUFFER_BIT);
            // 1) mark where the glass really is on the screen (nothing in front of it)
            GL11.glStencilFunc(GL11.GL_ALWAYS, 1, 0xFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_REPLACE);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(false);
            for (Piece p : pieces) quad(p.m, p.x1, p.y1, p.x2, p.y2, z);
            // 2) inside the marked area, push the depth to the far plane so things behind the wall can be drawn there
            GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            GL11.glDepthRange(1.0D, 1.0D);
            for (Piece p : pieces) quad(p.m, p.x1, p.y1, p.x2, p.y2, z, 190, 200, 212);
            RenderSystem.colorMask(false, false, false, false);
            GL11.glDepthRange(0.0D, 1.0D);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.colorMask(true, true, true, true);
            // 3) the reflection, only inside the marked area
            GL11.glFrontFace(GL11.GL_CW); // flipped models have their triangles the other way round
            if (blocks && !blocksBroken) {
                try {
                    drawBlocks(mc, pose, facing, p0, n, bp, group);
                } catch (Throwable t) {
                    blocksBroken = true;
                    KikoMod.LOGGER.warn("[kiko] mirror: drawing blocks failed, only creatures will be reflected", t);
                    GL11.glFrontFace(GL11.GL_CW);
                }
            }
            if (!targets.isEmpty()) drawCreatures(mc, pose, targets, p0, n, bp, partialTick);
            GL11.glFrontFace(GL11.GL_CCW);
            // 4) put the glass's own depth back, so shader packs (which shade from the depth buffer) still see a solid mirror
            GL11.glStencilFunc(GL11.GL_EQUAL, 1, 0xFF);
            RenderSystem.colorMask(false, false, false, false);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
            for (Piece p : pieces) quad(p.m, p.x1, p.y1, p.x2, p.y2, z);
        } catch (Throwable t) {
            if (++errors >= 5) broken = true;
            KikoMod.LOGGER.warn("[kiko] mirror: reflection failed (" + errors + ")", t);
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

    private static net.minecraft.world.level.block.state.properties.BooleanProperty joinProp(Direction d) {
        return switch (d) {
            case NORTH -> net.minecraft.world.level.block.state.properties.BlockStateProperties.NORTH;
            case EAST -> net.minecraft.world.level.block.state.properties.BlockStateProperties.EAST;
            case SOUTH -> net.minecraft.world.level.block.state.properties.BlockStateProperties.SOUTH;
            case WEST -> net.minecraft.world.level.block.state.properties.BlockStateProperties.WEST;
            case UP -> net.minecraft.world.level.block.state.properties.BlockStateProperties.UP;
            default -> net.minecraft.world.level.block.state.properties.BlockStateProperties.DOWN;
        };
    }

    private static void quad(Matrix4f m, float x1, float y1, float x2, float y2, float z) {
        quad(m, x1, y1, x2, y2, z, 0, 0, 0);
    }

    private static void quad(Matrix4f m, float x1, float y1, float x2, float y2, float z, int r, int g, int b) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.vertex(m, x1, y1, z).color(r, g, b, 255).endVertex();
        bb.vertex(m, x2, y1, z).color(r, g, b, 255).endVertex();
        bb.vertex(m, x2, y2, z).color(r, g, b, 255).endVertex();
        bb.vertex(m, x1, y2, z).color(r, g, b, 255).endVertex();
        BufferUploader.drawWithShader(bb.end());
    }

    /** Draws the blocks in a box in front of the mirror (about 20 x 20, a bit more than the mirror's height), flipped across the glass. */
    private static void drawBlocks(Minecraft mc, PoseStack pose, Direction facing, Vec3 p0, Vec3 n, BlockPos leader, List<BlockPos> group) {
        if (blockBuffers == null) {
            blockBuffers = new LinkedHashMap<>();
            for (RenderType rt : RenderType.chunkBufferLayers()) blockBuffers.put(rt, new BufferBuilder(rt.bufferSize()));
        }
        Direction right = MirrorBlock.rightOf(facing);
        int tmin = 0, tmax = 0, ymin = 0, ymax = 0;
        for (BlockPos g : group) {
            int t = (g.getX() - leader.getX()) * right.getStepX() + (g.getZ() - leader.getZ()) * right.getStepZ();
            int dy = g.getY() - leader.getY();
            tmin = Math.min(tmin, t); tmax = Math.max(tmax, t);
            ymin = Math.min(ymin, dy); ymax = Math.max(ymax, dy);
        }
        tmin -= 8; tmax += 8;
        while (tmax - tmin + 1 > MAX_WIDTH) { tmin++; tmax--; }
        ymin -= 4; ymax += 8;

        var level = mc.level;
        var renderer = mc.getBlockRenderer();
        MultiBufferSource.BufferSource source = MultiBufferSource.immediateWithBuffers(blockBuffers, new BufferBuilder(256));
        RandomSource random = RandomSource.create();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        double c = 2.0D * p0.dot(n);
        pose.pushPose();
        // reflection across the plane through p0 with normal n:  p' = p - 2((p - p0).n) n
        pose.translate(n.x * c - leader.getX(), n.y * c - leader.getY(), n.z * c - leader.getZ());
        pose.scale(n.x != 0 ? -1.0F : 1.0F, 1.0F, n.z != 0 ? -1.0F : 1.0F);
        try {
            for (int d = 0; d <= DEPTH; d++) { // layer 0 = the mirror's own layer: walls and blocks right beside it stick out in front of the glass
                for (int t = tmin; t <= tmax; t++) {
                    for (int h = ymin; h <= ymax; h++) {
                        mp.set(leader.getX() + right.getStepX() * t + facing.getStepX() * d, leader.getY() + h,
                                leader.getZ() + right.getStepZ() * t + facing.getStepZ() * d);
                        BlockState bs = level.getBlockState(mp);
                        if (bs.isAir() || bs.getRenderShape() != RenderShape.MODEL || bs.getBlock() instanceof MirrorBlock) continue;
                        pose.pushPose();
                        pose.translate(mp.getX(), mp.getY(), mp.getZ());
                        renderer.renderBatched(bs, mp, level, pose, source.getBuffer(ItemBlockRenderTypes.getChunkRenderType(bs)), true, random);
                        pose.popPose();
                    }
                }
            }
            source.endBatch();
        } finally {
            pose.popPose();
        }
    }

    private static void drawCreatures(Minecraft mc, PoseStack pose, List<LivingEntity> targets, Vec3 p0, Vec3 n, BlockPos bp, float partialTick) {
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean hitboxes = dispatcher.shouldRenderHitBoxes();
        dispatcher.setRenderShadow(false);
        dispatcher.setRenderHitBoxes(false);
        var source = MultiBufferSource.immediate(new BufferBuilder(2048));
        try {
            double c = 2.0D * p0.dot(n);
            for (LivingEntity e : targets) {
                double x = Mth.lerp(partialTick, e.xOld, e.getX());
                double y = Mth.lerp(partialTick, e.yOld, e.getY());
                double zz = Mth.lerp(partialTick, e.zOld, e.getZ());
                float yaw = Mth.lerp(partialTick, e.yRotO, e.getYRot());
                pose.pushPose();
                pose.translate(n.x * c - bp.getX(), n.y * c - bp.getY(), n.z * c - bp.getZ());
                pose.scale(n.x != 0 ? -1.0F : 1.0F, 1.0F, n.z != 0 ? -1.0F : 1.0F);
                int light = dispatcher.getRenderer(e).getPackedLightCoords(e, partialTick);
                dispatcher.render(e, x, y, zz, yaw, partialTick, pose, source, light);
                pose.popPose();
            }
            source.endBatch();
        } finally {
            dispatcher.setRenderShadow(true);
            dispatcher.setRenderHitBoxes(hitboxes);
        }
    }
}
