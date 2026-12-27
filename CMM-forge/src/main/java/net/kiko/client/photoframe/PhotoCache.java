package net.kiko.client.photoframe;

import com.mojang.blaze3d.platform.NativeImage;
import net.kiko.KikoMod;
import net.kiko.photoframe.ImageInfo;
import net.kiko.photoframe.PhotoNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The pictures this player has seen. The originals are kept in the game folder "cmm_photos" (named by their SHA-256), so each is
 * downloaded from the server only once; for drawing, a picture is shrunk to at most 1024 pixels on its long side.
 */
public final class PhotoCache {

    public record Photo(ResourceLocation texture, int width, int height) {}

    private static final int DRAW_MAX = 1024;

    private static final Map<String, Photo> READY = new HashMap<>();
    private static final Set<String> LOADING = new HashSet<>();
    private static final Map<String, Long> NEXT_ASK = new HashMap<>();
    private static final Map<String, byte[][]> INCOMING = new HashMap<>();

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CMM photo loader");
        t.setDaemon(true);
        return t;
    });

    private PhotoCache() {}

    private static Path dir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("cmm_photos");
    }

    /** The picture if it is ready to draw; otherwise null (and it is being loaded or fetched from the server). */
    public static Photo get(String hash) {
        Photo p = READY.get(hash);
        if (p != null) return p;
        if (LOADING.contains(hash) || !PhotoNet.validHash(hash)) return null;
        Path file = dir().resolve(hash + ".bin");
        if (Files.isRegularFile(file)) {
            load(hash, file, null);
            return null;
        }
        long now = System.currentTimeMillis();
        if (now >= NEXT_ASK.getOrDefault(hash, 0L)) {
            NEXT_ASK.put(hash, now + 15_000L);
            PhotoNet.CHANNEL.sendToServer(new PhotoNet.Request(hash));
        }
        return null;
    }

    /** A picture you just uploaded can be shown at once, without asking the server for it again. */
    public static void remember(String hash, byte[] bytes) {
        if (READY.containsKey(hash) || LOADING.contains(hash)) return;
        load(hash, null, bytes);
    }

    private static void load(String hash, Path file, byte[] known) {
        LOADING.add(hash);
        WORKER.execute(() -> {
            NativeImage shown = null;
            try {
                byte[] bytes = known != null ? known : Files.readAllBytes(file);
                if (ImageInfo.check(bytes) != null) throw new IOException("not a usable picture");
                try (NativeImage full = NativeImage.read(new ByteArrayInputStream(bytes))) {
                    shown = shrink(full);
                }
                NativeImage image = shown;
                Minecraft.getInstance().execute(() -> {
                    DynamicTexture tex = new DynamicTexture(image);
                    ResourceLocation id = new ResourceLocation(KikoMod.MOD_ID, "photo/" + hash);
                    Minecraft.getInstance().getTextureManager().register(id, tex);
                    tex.setFilter(true, false);
                    READY.put(hash, new Photo(id, image.getWidth(), image.getHeight()));
                    LOADING.remove(hash);
                });
            } catch (Exception e) {
                KikoMod.LOGGER.warn("Could not load a picture: {}", e.toString());
                if (shown != null) shown.close();
                NEXT_ASK.put(hash, System.currentTimeMillis() + 60_000L);
                Minecraft.getInstance().execute(() -> LOADING.remove(hash));
            }
        });
    }

    /** Area-averaged shrink so the long side is at most DRAW_MAX (a smaller picture is copied as it is). */
    private static NativeImage shrink(NativeImage src) {
        int w = src.getWidth(), h = src.getHeight();
        double scale = Math.min(1.0D, (double) DRAW_MAX / Math.max(w, h));
        int nw = Math.max(1, (int) Math.round(w * scale)), nh = Math.max(1, (int) Math.round(h * scale));
        NativeImage out = new NativeImage(nw, nh, false);
        for (int y = 0; y < nh; y++) {
            int y0 = (int) Math.floor(y / scale), y1 = Math.min(h, Math.max(y0 + 1, (int) Math.ceil((y + 1) / scale)));
            for (int x = 0; x < nw; x++) {
                int x0 = (int) Math.floor(x / scale), x1 = Math.min(w, Math.max(x0 + 1, (int) Math.ceil((x + 1) / scale)));
                long a = 0, b = 0, g = 0, r = 0;
                int n = 0;
                for (int yy = y0; yy < y1; yy++) {
                    for (int xx = x0; xx < x1; xx++) {
                        int p = src.getPixelRGBA(xx, yy); // 0xAABBGGRR
                        a += (p >>> 24) & 255; b += (p >> 16) & 255; g += (p >> 8) & 255; r += p & 255;
                        n++;
                    }
                }
                out.setPixelRGBA(x, y, ((int) (a / n) << 24) | ((int) (b / n) << 16) | ((int) (g / n) << 8) | (int) (r / n));
            }
        }
        return out;
    }

    /** A piece of a picture arrived from the server. */
    public static void onChunk(String hash, int total, byte[] data) {
        if (total <= 0 || total > 100) return;
        // the server numbers the pieces in order, so they are appended as they come
        byte[][] parts = INCOMING.computeIfAbsent(hash, k -> new byte[total][]);
        if (parts.length != total) { INCOMING.remove(hash); return; }
        int at = 0;
        while (at < parts.length && parts[at] != null) at++;
        if (at >= parts.length) return;
        parts[at] = data;
        if (at + 1 < parts.length) return;
        INCOMING.remove(hash);
        int length = 0;
        for (byte[] p : parts) length += p.length;
        byte[] all = new byte[length];
        int o = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, all, o, p.length); o += p.length; }
        WORKER.execute(() -> {
            try {
                String check = hex(MessageDigest.getInstance("SHA-256").digest(all));
                if (!check.equals(hash)) throw new IOException("picture arrived damaged");
                Files.createDirectories(dir());
                Path file = dir().resolve(hash + ".bin");
                Files.write(file, all);
                Minecraft.getInstance().execute(() -> { if (!READY.containsKey(hash) && !LOADING.contains(hash)) load(hash, file, all); });
            } catch (Exception e) {
                KikoMod.LOGGER.warn("Could not store a picture: {}", e.toString());
            }
        });
    }

    /** The server does not have this picture (it is not asked for again for a minute). */
    public static void onMissing(String hash) {
        NEXT_ASK.put(hash, System.currentTimeMillis() + 60_000L);
    }

    static String hex(byte[] h) {
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    static String sha256(byte[] data) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            return "";
        }
    }
}
