package net.kiko.photoframe;

import net.kiko.KikoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Pictures travel as the original file (nothing is recompressed). A player sends the file in pieces; the server checks it, keeps it
 * in the world folder "kiko_photos" under the SHA-256 of its bytes and puts that name on the frame. Everybody who sees the frame
 * asks the server for the file once (and keeps a copy on their own computer).
 */
public final class PhotoNet {

    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(KikoMod.MOD_ID, "photoframe"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    /** Size of one piece going to the server (a packet to the server may hold about 32 KB). */
    public static final int UP_CHUNK = 30_000;
    /** Size of one piece coming to a player. */
    public static final int DOWN_CHUNK = 200_000;

    public static final int ACT_SHAPE = 0, ACT_CLEAR = 1, ACT_BG = 2;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CMM photo worker");
        t.setDaemon(true);
        return t;
    });

    private static final class Assembly {
        final BlockPos pos;
        final byte[] data;
        final int total;
        int next;
        int length;

        Assembly(BlockPos pos, int total) {
            this.pos = pos;
            this.total = total;
            this.data = new byte[total * UP_CHUNK];
        }
    }

    private static final Map<UUID, Assembly> UPLOADS = new HashMap<>();

    private PhotoNet() {}

    public static boolean validHash(String h) {
        if (h == null || h.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = h.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return false;
        }
        return true;
    }

    private static Path dir(MinecraftServer server) throws IOException {
        Path d = server.getWorldPath(LevelResource.ROOT).resolve("kiko_photos");
        Files.createDirectories(d);
        return d;
    }

    private static String sha256(byte[] data) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean canEdit(ServerPlayer player, BlockPos pos) {
        if (player == null || !player.getAbilities().mayBuild) return false;
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 400.0D) return false;
        return player.level().isLoaded(pos) && player.level().getBlockEntity(pos) instanceof PhotoFrameBlockEntity;
    }

    // ---------------------------------------------------------------- client -> server: a piece of a picture

    public record Upload(BlockPos pos, int index, int total, byte[] data) {
        static void encode(Upload m, FriendlyByteBuf buf) {
            buf.writeBlockPos(m.pos);
            buf.writeVarInt(m.index);
            buf.writeVarInt(m.total);
            buf.writeByteArray(m.data);
        }

        static Upload decode(FriendlyByteBuf buf) {
            return new Upload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(UP_CHUNK));
        }

        static void handle(Upload m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (!canEdit(player, m.pos)) return;
                int maxPieces = ImageInfo.MAX_BYTES / UP_CHUNK + 2;
                if (m.total <= 0 || m.total > maxPieces || m.data.length > UP_CHUNK) { UPLOADS.remove(player.getUUID()); return; }
                Assembly a = UPLOADS.get(player.getUUID());
                if (m.index == 0) {
                    a = new Assembly(m.pos, m.total);
                    UPLOADS.put(player.getUUID(), a);
                }
                if (a == null || !a.pos.equals(m.pos) || a.total != m.total || m.index != a.next) { UPLOADS.remove(player.getUUID()); return; }
                System.arraycopy(m.data, 0, a.data, m.index * UP_CHUNK, m.data.length);
                a.length += m.data.length;
                a.next++;
                if (a.next < a.total) return;
                UPLOADS.remove(player.getUUID());
                byte[] bytes = Arrays.copyOf(a.data, a.length);
                MinecraftServer server = player.server;
                BlockPos pos = a.pos;
                WORKER.execute(() -> finish(server, player, pos, bytes));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    private static void finish(MinecraftServer server, ServerPlayer player, BlockPos pos, byte[] bytes) {
        String problem = ImageInfo.check(bytes);
        String hash = problem == null ? sha256(bytes) : null;
        if (problem == null) {
            try {
                Path file = dir(server).resolve(hash + ".bin");
                if (!Files.isRegularFile(file)) Files.write(file, bytes);
            } catch (IOException e) {
                KikoMod.LOGGER.warn("Could not save a picture: {}", e.toString());
                problem = "The server could not save the picture.";
            }
        }
        String error = problem;
        server.execute(() -> {
            if (error != null) {
                player.displayClientMessage(Component.literal(error), true);
                return;
            }
            if (!canEdit(player, pos)) return;
            ((PhotoFrameBlockEntity) player.level().getBlockEntity(pos)).setPhoto(hash);
            player.displayClientMessage(Component.literal("Picture uploaded. Everyone can see it."), true);
        });
    }

    // ---------------------------------------------------------------- client -> server: shape / clear

    public record Action(BlockPos pos, int action, int value) {
        static void encode(Action m, FriendlyByteBuf buf) { buf.writeBlockPos(m.pos); buf.writeVarInt(m.action); buf.writeVarInt(m.value); }
        static Action decode(FriendlyByteBuf buf) { return new Action(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()); }

        static void handle(Action m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (!canEdit(player, m.pos)) return;
                var level = player.level();
                BlockState state = level.getBlockState(m.pos);
                if (m.action == ACT_SHAPE && state.getBlock() instanceof PhotoFrameBlock) {
                    level.setBlock(m.pos, state.setValue(PhotoFrameBlock.SHAPE, Math.max(0, Math.min(2, m.value))), 3);
                } else if (m.action == ACT_CLEAR && level.getBlockEntity(m.pos) instanceof PhotoFrameBlockEntity be) {
                    be.setPhoto("");
                } else if (m.action == ACT_BG && level.getBlockEntity(m.pos) instanceof PhotoFrameBlockEntity be) {
                    be.setBlackBackground(m.value != 0);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ---------------------------------------------------------------- client -> server: please send me this picture

    public record Request(String hash) {
        static void encode(Request m, FriendlyByteBuf buf) { buf.writeUtf(m.hash, 64); }
        static Request decode(FriendlyByteBuf buf) { return new Request(buf.readUtf(64)); }

        static void handle(Request m, Supplier<NetworkEvent.Context> ctx) {
            ServerPlayer player = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (player == null || !validHash(m.hash)) return;
                MinecraftServer server = player.server;
                WORKER.execute(() -> {
                    byte[] data = null;
                    try {
                        Path file = dir(server).resolve(m.hash + ".bin");
                        if (Files.isRegularFile(file)) data = Files.readAllBytes(file);
                    } catch (IOException e) {
                        KikoMod.LOGGER.warn("Could not read a picture: {}", e.toString());
                    }
                    if (data == null) {
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Missing(m.hash));
                        return;
                    }
                    int total = (data.length + DOWN_CHUNK - 1) / DOWN_CHUNK;
                    for (int i = 0; i < total; i++) {
                        byte[] part = Arrays.copyOfRange(data, i * DOWN_CHUNK, Math.min(data.length, (i + 1) * DOWN_CHUNK));
                        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Chunk(m.hash, i, total, part));
                    }
                });
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ---------------------------------------------------------------- server -> client

    public record Chunk(String hash, int index, int total, byte[] data) {
        static void encode(Chunk m, FriendlyByteBuf buf) {
            buf.writeUtf(m.hash, 64);
            buf.writeVarInt(m.index);
            buf.writeVarInt(m.total);
            buf.writeByteArray(m.data);
        }

        static Chunk decode(FriendlyByteBuf buf) {
            return new Chunk(buf.readUtf(64), buf.readVarInt(), buf.readVarInt(), buf.readByteArray(DOWN_CHUNK));
        }

        static void handle(Chunk m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> net.kiko.client.photoframe.PhotoCache.onChunk(m.hash, m.total, m.data)));
            ctx.get().setPacketHandled(true);
        }
    }

    public record Missing(String hash) {
        static void encode(Missing m, FriendlyByteBuf buf) { buf.writeUtf(m.hash, 64); }
        static Missing decode(FriendlyByteBuf buf) { return new Missing(buf.readUtf(64)); }

        static void handle(Missing m, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> net.kiko.client.photoframe.PhotoCache.onMissing(m.hash)));
            ctx.get().setPacketHandled(true);
        }
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void onSetup(FMLCommonSetupEvent event) {
            CHANNEL.registerMessage(0, Upload.class, Upload::encode, Upload::decode, Upload::handle);
            CHANNEL.registerMessage(1, Action.class, Action::encode, Action::decode, Action::handle);
            CHANNEL.registerMessage(2, Request.class, Request::encode, Request::decode, Request::handle);
            CHANNEL.registerMessage(3, Chunk.class, Chunk::encode, Chunk::decode, Chunk::handle);
            CHANNEL.registerMessage(4, Missing.class, Missing::encode, Missing::decode, Missing::handle);
        }
    }
}
