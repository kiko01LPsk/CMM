package net.kiko.client.sitlay;

import com.mojang.blaze3d.platform.InputConstants;
import net.kiko.KikoMod;
import net.kiko.sitlay.SitLay;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Keys for sitting and laying down, the lying pose on clients, and the movement lock while lying. */
public final class SitLayClient {

    /** Both unbound by default: set them in Controls. */
    public static final KeyMapping SIT = new KeyMapping("Sit down", InputConstants.UNKNOWN.getValue(), net.kiko.client.PoseBindings.CATEGORY);
    public static final KeyMapping LAY = new KeyMapping("Lay down", InputConstants.UNKNOWN.getValue(), net.kiko.client.PoseBindings.CATEGORY);

    private SitLayClient() {}

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void onKeys(RegisterKeyMappingsEvent event) {
            event.register(SIT);
            event.register(LAY);
        }

        @SubscribeEvent
        public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(SitLay.SEAT, NoopRenderer::new);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) { SitLay.LAYING.clear(); return; }
            while (SIT.consumeClick()) {
                if (mc.screen == null) SitLay.CHANNEL.sendToServer(new SitLay.Action(SitLay.SIT));
            }
            while (LAY.consumeClick()) {
                if (mc.screen == null) SitLay.CHANNEL.sendToServer(new SitLay.Action(SitLay.LAY));
            }
        }

        /** Everyone who is lying down gets the lying pose on this client too (and loses it when they stand up). */
        @SubscribeEvent
        public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.START || !event.player.level().isClientSide) return;
            Player p = event.player;
            if (SitLay.LAYING.contains(p.getUUID())) {
                if (p.getForcedPose() != Pose.SLEEPING) p.setForcedPose(Pose.SLEEPING);
            } else if (p.getForcedPose() == Pose.SLEEPING) {
                p.setForcedPose(null);
            }
        }

        /**
         * A lying player is drawn with the head end towards where they look, so the mouse picks the direction.
         * The renderer turns a lying body by its body yaw; we add the difference to the wanted angle
         * (90 - view yaw: the sleeping pose is drawn rotated by 90 minus the direction its head points to).
         */
        @SubscribeEvent
        public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
            if (!(event.getEntity() instanceof Player p) || !SitLay.LAYING.contains(p.getUUID())) return;
            float pt = event.getPartialTick();
            float actual = net.minecraft.util.Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
            float wanted = 90.0F - net.minecraft.util.Mth.rotLerp(pt, p.yRotO, p.getYRot());
            event.getPoseStack().mulPose(com.mojang.math.Axis.YP.rotationDegrees(wanted - actual));
        }

        /** While you lie down you cannot walk; any movement key or jump gets you up. */
        @SubscribeEvent
        public static void onInput(MovementInputUpdateEvent event) {
            if (!SitLay.LAYING.contains(event.getEntity().getUUID())) return;
            var in = event.getInput();
            if (in.forwardImpulse != 0 || in.leftImpulse != 0 || in.jumping || in.shiftKeyDown) {
                SitLay.CHANNEL.sendToServer(new SitLay.Action(SitLay.STAND));
            }
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.jumping = false;
            in.up = in.down = in.left = in.right = false;
        }
    }
}
