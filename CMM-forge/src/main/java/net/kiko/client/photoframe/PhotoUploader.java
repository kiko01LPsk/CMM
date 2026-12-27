package net.kiko.client.photoframe;

import net.kiko.KikoMod;
import net.kiko.photoframe.ImageInfo;
import net.kiko.photoframe.PhotoNet;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Sends a picture to the server a few pieces per tick, so a big picture does not flood the connection. */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT)
public final class PhotoUploader {

    private static final int PER_TICK = 8;

    private static final ArrayDeque<PhotoNet.Upload> QUEUE = new ArrayDeque<>();
    private static int totalPieces;

    private PhotoUploader() {}

    /** null if started, otherwise why the picture was refused. */
    public static String start(BlockPos pos, byte[] bytes) {
        String problem = ImageInfo.check(bytes);
        if (problem != null) return problem;
        QUEUE.clear();
        int total = (bytes.length + PhotoNet.UP_CHUNK - 1) / PhotoNet.UP_CHUNK;
        for (int i = 0; i < total; i++) {
            byte[] part = Arrays.copyOfRange(bytes, i * PhotoNet.UP_CHUNK, Math.min(bytes.length, (i + 1) * PhotoNet.UP_CHUNK));
            QUEUE.add(new PhotoNet.Upload(pos, i, total, part));
        }
        totalPieces = total;
        // the uploader keeps a copy so the picture can be shown at once
        PhotoCache.remember(PhotoCache.sha256(bytes), bytes);
        return null;
    }

    /** 0..1 while sending, -1 when idle. */
    public static float progress() {
        if (QUEUE.isEmpty() || totalPieces == 0) return -1.0F;
        return 1.0F - (float) QUEUE.size() / totalPieces;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (int i = 0; i < PER_TICK && !QUEUE.isEmpty(); i++) PhotoNet.CHANNEL.sendToServer(QUEUE.poll());
    }
}
