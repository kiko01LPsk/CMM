package net.kiko.stopwatch;

import net.kiko.KikoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * The speed set in the stopwatch menu. It is a movement speed multiplier (1 = normal, 0.5 = half, 2 = double) kept on the player,
 * and only active while a stopwatch is somewhere in their inventory.
 */
public final class StopwatchSpeed {

    public static final float MIN = 0.1F, MAX = 10.0F;
    private static final String KEY = "kiko_stopwatch_speed";
    private static final UUID MODIFIER_ID = UUID.fromString("5f1c3a52-7a53-4c0e-9a0b-6b6f0c7d2e11");
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "stopwatch"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private StopwatchSpeed() {}

    /** Client to server: the speed the player picked. */
    public record SetSpeed(float speed) {
        static void encode(SetSpeed m, FriendlyByteBuf buf) { buf.writeFloat(m.speed); }
        static SetSpeed decode(FriendlyByteBuf buf) { return new SetSpeed(buf.readFloat()); }
        static void handle(SetSpeed m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (player == null || !hasStopwatch(player)) return;
                float v = Float.isNaN(m.speed) ? 1.0F : Math.max(MIN, Math.min(MAX, m.speed));
                player.getPersistentData().putFloat(KEY, v);
                apply(player);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    static boolean hasStopwatch(Player player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() instanceof StopwatchItem) return true;
        }
        return false;
    }

    static float speedOf(Player player) {
        var data = player.getPersistentData();
        return data.contains(KEY) ? data.getFloat(KEY) : 1.0F;
    }

    /** Puts the right modifier on the movement speed attribute (or takes it off). */
    static void apply(ServerPlayer player) {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;
        float speed = hasStopwatch(player) ? speedOf(player) : 1.0F;
        AttributeModifier old = attr.getModifier(MODIFIER_ID);
        if (Math.abs(speed - 1.0F) < 0.001F) {
            if (old != null) attr.removeModifier(MODIFIER_ID);
            return;
        }
        double amount = speed - 1.0D;
        if (old != null && Math.abs(old.getAmount() - amount) < 0.0001D) return;
        if (old != null) attr.removeModifier(MODIFIER_ID);
        attr.addTransientModifier(new AttributeModifier(MODIFIER_ID, "Stopwatch speed", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** What the client reads to fill the slider: the speed currently applied to this player. */
    public static float currentOn(Player player) {
        AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier m = attr == null ? null : attr.getModifier(MODIFIER_ID);
        return m == null ? 1.0F : (float) (1.0D + m.getAmount());
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            CHANNEL.registerMessage(0, SetSpeed.class, SetSpeed::encode, SetSpeed::decode, SetSpeed::handle);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID)
    public static final class Events {
        /** Once a second: keeps the modifier in step with having a stopwatch (also after dying, relogging, dropping it). */
        @SubscribeEvent
        public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
            if (player.tickCount % 20 == 0) apply(player);
        }
    }
}
