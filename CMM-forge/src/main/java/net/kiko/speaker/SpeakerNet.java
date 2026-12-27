package net.kiko.speaker;

import net.kiko.KikoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The speaker window talks to the server through this: save the settings, or save them and press Play / Stop. */
public final class SpeakerNet {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "speaker"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    public static final int SAVE = 0, PLAY = 1, STOP = 2;

    private SpeakerNet() {}

    public record Set(BlockPos pos, String url, int delay, int volume, boolean loop, int action) {
        static void encode(Set m, FriendlyByteBuf buf) {
            buf.writeBlockPos(m.pos);
            buf.writeUtf(m.url, 1024);
            buf.writeVarInt(m.delay);
            buf.writeVarInt(m.volume);
            buf.writeBoolean(m.loop);
            buf.writeVarInt(m.action);
        }

        static Set decode(FriendlyByteBuf buf) {
            return new Set(buf.readBlockPos(), buf.readUtf(1024), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt());
        }

        static boolean validUrl(String url) {
            return url.regionMatches(true, 0, "http://", 0, 7) || url.regionMatches(true, 0, "https://", 0, 8)
                    || url.regionMatches(true, 0, "file:", 0, 5);
        }

        static void handle(Set m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer sender = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sender == null || !sender.getAbilities().mayBuild) return;
                Level level = sender.level();
                if (sender.distanceToSqr(m.pos.getX() + 0.5D, m.pos.getY() + 0.5D, m.pos.getZ() + 0.5D) > 256.0D) return;
                if (!level.isLoaded(m.pos) || !(level.getBlockEntity(m.pos) instanceof SpeakerBlockEntity be)) return;
                String url = m.url.trim();
                for (int i = 0; i < url.length(); i++) if (Character.isISOControl(url.charAt(i))) return;
                if (!url.isEmpty() && !validUrl(url)) return;
                boolean playing = be.isPlaying();
                long start = be.getStartTick();
                switch (m.action) {
                    case PLAY -> { if (url.isEmpty()) return; playing = true; start = level.getGameTime(); }
                    case STOP -> playing = false;
                    default -> { }
                }
                be.set(url, m.delay, m.volume, m.loop, playing, start);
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
