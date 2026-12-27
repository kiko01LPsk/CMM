package net.kiko.mirror;

import net.kiko.KikoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The mirror window tells the server who shows up in the mirror. */
public final class MirrorNet {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "mirror"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private MirrorNet() {}

    public record Set(BlockPos pos, boolean players, boolean others, boolean room) {
        static void encode(Set m, FriendlyByteBuf buf) { buf.writeBlockPos(m.pos); buf.writeBoolean(m.players); buf.writeBoolean(m.others); buf.writeBoolean(m.room); }
        static Set decode(FriendlyByteBuf buf) { return new Set(buf.readBlockPos(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean()); }

        static void handle(Set m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (player == null || !player.getAbilities().mayBuild) return;
                if (player.distanceToSqr(m.pos.getX() + 0.5D, m.pos.getY() + 0.5D, m.pos.getZ() + 0.5D) > 100.0D) return;
                if (!player.level().isLoaded(m.pos)) return;
                for (BlockPos g : MirrorBlock.group(player.level(), m.pos)) { // every connected mirror gets the same settings
                    if (player.level().getBlockEntity(g) instanceof MirrorBlockEntity be) be.set(m.players, m.others, m.room);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            CHANNEL.registerMessage(0, Set.class, Set::encode, Set::decode, Set::handle);
        }
    }
}
