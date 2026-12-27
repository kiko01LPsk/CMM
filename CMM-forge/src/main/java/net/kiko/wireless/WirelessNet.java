package net.kiko.wireless;

import net.kiko.KikoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The tuner window tells the server which number to give the device. */
public final class WirelessNet {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "wireless"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private WirelessNet() {}

    public record SetChannel(BlockPos pos, int channel) {
        static void encode(SetChannel m, FriendlyByteBuf buf) { buf.writeBlockPos(m.pos); buf.writeVarInt(m.channel); }
        static SetChannel decode(FriendlyByteBuf buf) { return new SetChannel(buf.readBlockPos(), buf.readVarInt()); }

        static void handle(SetChannel m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (player == null || !player.getAbilities().mayBuild) return;
                boolean holding = player.getMainHandItem().getItem() instanceof WirelessTunerItem
                        || player.getOffhandItem().getItem() instanceof WirelessTunerItem;
                if (!holding) return;
                if (player.distanceToSqr(m.pos.getX() + 0.5D, m.pos.getY() + 0.5D, m.pos.getZ() + 0.5D) > 64.0D) return;
                var level = player.serverLevel();
                if (!level.isLoaded(m.pos) || !(level.getBlockEntity(m.pos) instanceof WirelessBlockEntity be)) return;
                int channel = Math.max(0, Math.min(WirelessBlockEntity.MAX_CHANNEL, m.channel));
                be.setChannel(channel);
                if (channel == 0) {
                    player.displayClientMessage(Component.literal("Unpaired."), true);
                    return;
                }
                int others = WirelessRegistry.get(level).count(channel) - 1;
                player.displayClientMessage(Component.literal(others > 0
                        ? "Channel " + channel + " is already paired with " + others + " other device" + (others == 1 ? "" : "s")
                                + ". This one was added too: you can pair as many as you like."
                        : "Channel " + channel + " set. Nothing else uses it yet."), true);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            CHANNEL.registerMessage(0, SetChannel.class, SetChannel::encode, SetChannel::decode, SetChannel::handle);
        }
    }
}
