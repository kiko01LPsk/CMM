package net.kiko.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.kiko.block.ShadowBlock;
import net.kiko.block.ShadowBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws a shadow block as a dark see-through cube. Every corner gets its own darkness, averaged from the shadow blocks that
 * meet there, so cubes of different levels blend smoothly into each other and the outer edges fade out softly.
 */
public class ShadowRenderer implements BlockEntityRenderer<ShadowBlockEntity> {

    private static final ResourceLocation WHITE = new ResourceLocation("minecraft", "textures/misc/white.png");

    // corners of each face, counter-clockwise seen from outside: {nx, ny, nz, then 4 x (x, y, z)}
    private static final int[][] FACES = {
            {0, 1, 0, /**/ 0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0},
            {0, -1, 0, /**/ 0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1},
            {0, 0, -1, /**/ 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0},
            {0, 0, 1, /**/ 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1},
            {-1, 0, 0, /**/ 0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0},
            {1, 0, 0, /**/ 1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1},
    };

    public ShadowRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(ShadowBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || !(be.getBlockState().getBlock() instanceof ShadowBlock)) return;
        BlockPos pos = be.getBlockPos();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int[] f : FACES) {
            if (level.getBlockState(mp.set(pos.getX() + f[0], pos.getY() + f[1], pos.getZ() + f[2])).getBlock() instanceof ShadowBlock) continue;
            for (int i = 0; i < 4; i++) {
                int x = f[3 + i * 3], y = f[4 + i * 3], z = f[5 + i * 3];
                int a = cornerAlpha(level, pos, x, y, z, mp);
                vc.vertex(m, x, y, z).color(0, 0, 0, a).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(n, f[0], f[1], f[2]).endVertex();
            }
        }
    }

    /** Darkness at one corner: the average of the shadow blocks around it, fading out where there are none. */
    private static int cornerAlpha(Level level, BlockPos pos, int vx, int vy, int vz, BlockPos.MutableBlockPos mp) {
        float sum = 0.0F;
        int count = 0;
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) for (int k = 0; k < 2; k++) {
            BlockState s = level.getBlockState(mp.set(pos.getX() + vx - 1 + i, pos.getY() + vy - 1 + j, pos.getZ() + vz - 1 + k));
            if (s.getBlock() instanceof ShadowBlock) {
                sum += 20.0F + (s.getValue(ShadowBlock.LEVEL) - 1) * 220.0F / 14.0F;
                count++;
            }
        }
        if (count == 0) return 0;
        return Math.round(sum / count * (0.45F + 0.55F * count / 8.0F));
    }
}
