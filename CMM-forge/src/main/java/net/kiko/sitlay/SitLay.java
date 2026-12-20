package net.kiko.sitlay;

import net.kiko.KikoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Sit down and lay down on the ground, each with its own key (unbound by default).
 * Sitting: you ride an invisible seat. Laying: your pose is forced to "lying", everyone near you is told about it.
 * Everything here registers itself, so nothing else in the mod needs to change.
 */
public final class SitLay {

    public static final byte SIT = 1, LAY = 2, STAND = 0;
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "sit_lay"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    public static EntityType<SeatEntity> SEAT;

    /** Players that are lying down: on the server, everybody; on a client, everyone it was told about. */
    public static final Set<UUID> LAYING = Collections.synchronizedSet(new HashSet<>());

    private SitLay() {}

    // ── packets ───────────────────────────────────────────────────────────

    public record Action(byte action) {
        static void encode(Action m, FriendlyByteBuf buf) { buf.writeByte(m.action); }
        static Action decode(FriendlyByteBuf buf) { return new Action(buf.readByte()); }
        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> { if (player != null) perform(player, m.action); });
            ctx.get().setPacketHandled(true);
        }
    }

    public record State(UUID id, boolean laying) {
        static void encode(State m, FriendlyByteBuf buf) { buf.writeUUID(m.id); buf.writeBoolean(m.laying); }
        static State decode(FriendlyByteBuf buf) { return new State(buf.readUUID(), buf.readBoolean()); }
        static void handle(State m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> { if (m.laying) LAYING.add(m.id); else LAYING.remove(m.id); });
            ctx.get().setPacketHandled(true);
        }
    }

    // ── what the keys do (server side) ────────────────────────────────────

    private static void perform(ServerPlayer player, byte action) {
        boolean laying = LAYING.contains(player.getUUID());
        boolean sitting = player.getVehicle() instanceof SeatEntity;
        if (action == STAND) {
            if (laying) setLaying(player, false);
            return;
        }
        if (action == SIT) {
            if (sitting) { player.stopRiding(); return; }
            if (laying) setLaying(player, false);
            if (!player.onGround() || player.isPassenger() || player.isInWater() || player.isSpectator()) return;
            SeatEntity seat = new SeatEntity(SEAT, player.level());
            // The rider hangs 0.35 under the seat, and a sitting player model has its thighs about 0.625 above its feet,
            // so the seat sits 0.275 under the floor the player stands on: the player then sits right on it (stairs, slabs ...).
            seat.standY = player.getY();
            seat.setPos(player.getX(), player.getY() - 0.275D, player.getZ());
            seat.setYRot(player.getYRot());
            player.level().addFreshEntity(seat);
            player.startRiding(seat, true);
        } else if (action == LAY) {
            if (laying) { setLaying(player, false); return; }
            if (sitting) player.stopRiding();
            if (!player.onGround() || player.isPassenger() || player.isInWater() || player.isSpectator()) return;
            setLaying(player, true);
        }
    }

    private static void setLaying(ServerPlayer player, boolean laying) {
        if (laying) LAYING.add(player.getUUID()); else LAYING.remove(player.getUUID());
        player.setForcedPose(laying ? Pose.SLEEPING : null);
        player.refreshDimensions();
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new State(player.getUUID(), laying));
    }

    // ── events ────────────────────────────────────────────────────────────

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void onRegister(RegisterEvent event) {
            event.register(ForgeRegistries.Keys.ENTITY_TYPES, helper -> {
                SEAT = EntityType.Builder.<SeatEntity>of(SeatEntity::new, MobCategory.MISC)
                        .sized(0.01F, 0.01F).noSave().noSummon().fireImmune().clientTrackingRange(8).updateInterval(20)
                        .build("sit_seat");
                helper.register(new ResourceLocation(KikoMod.MOD_ID, "sit_seat"), SEAT);
            });
        }

        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            CHANNEL.registerMessage(0, Action.class, Action::encode, Action::decode, Action::handle);
            CHANNEL.registerMessage(1, State.class, State::encode, State::decode, State::handle);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID)
    public static final class GameEvents {
        /** The forced lying pose has to be kept up on the server too. */
        @SubscribeEvent
        public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
            if (LAYING.contains(player.getUUID())) {
                if (player.isPassenger() || player.isInWater() || player.isDeadOrDying() || !player.isAlive()) setLaying(player, false);
                else if (player.getForcedPose() != Pose.SLEEPING) player.setForcedPose(Pose.SLEEPING);
            }
        }

        /** Someone lying down is turned the way they look, so you can pick the direction with the mouse (both sides, every player). */
        @SubscribeEvent
        public static void onLyingTurn(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Player p = event.player;
            if (!LAYING.contains(p.getUUID())) return;
            // a lying player is drawn turned by its body yaw: head end towards where they look
            float body = 90.0F - p.getYRot();
            p.yBodyRot = body;
            p.yHeadRot = body;
        }

        @SubscribeEvent
        public static void onHurt(LivingHurtEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && LAYING.contains(player.getUUID())) setLaying(player, false);
        }

        /** A player that comes into range learns who is lying down. */
        @SubscribeEvent
        public static void onStartTracking(PlayerEvent.StartTracking event) {
            if (event.getTarget() instanceof Player target && LAYING.contains(target.getUUID())
                    && event.getEntity() instanceof ServerPlayer viewer) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new State(target.getUUID(), true));
            }
        }

        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            LAYING.remove(event.getEntity().getUUID());
        }
    }
}
