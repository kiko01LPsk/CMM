package net.kiko.client.speaker;

import net.kiko.KikoMod;
import net.kiko.screen.video.AudioStream;
import net.kiko.screen.video.MediaResolver;
import net.kiko.screen.video.VideoTools;
import net.kiko.speaker.SpeakerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Plays the sound of the speakers around you. Every speaker waits its own delay after Play, then plays from the right second,
 * quieter with distance and from the side where it stands (the sound is mono, so it can have a direction).
 */
@Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT)
public final class SpeakerPlayer {

    /** Blocks at full volume setting: the range is shorter when a speaker is turned down. */
    private static final double MAX_RANGE = 32.0D;
    private static final double MIN_RANGE = 8.0D;
    private static final int MAX_SPEAKERS = 8;

    private static final class Entry {
        Session session;
        String key = "";
    }

    private static final Map<BlockPos, Entry> ENTRIES = new HashMap<>();

    private SpeakerPlayer() {}

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) { stop(); return; }
        float master = mc.options.getSoundSourceVolume(SoundSource.MASTER) * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        var camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        long now = mc.level.getGameTime();

        List<SpeakerBlockEntity> candidates = new ArrayList<>();
        for (SpeakerBlockEntity be : SpeakerBlockEntity.CLIENT) {
            if (be.getLevel() != mc.level || be.isRemoved() || !be.isPlaying() || be.getUrl().isEmpty()) continue;
            if (now < be.getStartTick() + be.getDelay()) continue; // still waiting for its delay
            if (distance(be, cam) > range(be)) continue;
            candidates.add(be);
        }
        candidates.sort(Comparator.comparingDouble(be -> distance(be, cam)));

        HashSet<BlockPos> active = new HashSet<>();
        for (int i = 0; i < Math.min(MAX_SPEAKERS, candidates.size()); i++) {
            SpeakerBlockEntity be = candidates.get(i);
            BlockPos pos = be.getBlockPos().immutable();
            active.add(pos);
            Entry entry = ENTRIES.computeIfAbsent(pos, k -> new Entry());
            String key = be.getUrl() + "|" + be.getStartTick() + "|" + be.getDelay();
            if (entry.session == null || !key.equals(entry.key)) {
                if (entry.session != null) entry.session.cancel();
                entry.key = key;
                double elapsed = Math.max(0.0D, (now - be.getStartTick() - be.getDelay()) / 20.0D);
                entry.session = new Session(be.getUrl(), elapsed);
                entry.session.start();
            }
            Session s = entry.session;
            s.loop = be.isLoop();
            double dist = distance(be, cam);
            double falloff = Math.max(0.0D, 1.0D - dist / range(be));
            s.gain = (float) (master * (be.getVolume() / 100.0D) * falloff * falloff);
            // where it is, seen from the camera (the listener is the camera)
            Vec3 d = new Vec3(be.getBlockPos().getX() + 0.5D, be.getBlockPos().getY() + 0.4D, be.getBlockPos().getZ() + 0.5D).subtract(cam);
            var left = camera.getLeftVector();
            var up = camera.getUpVector();
            var look = camera.getLookVector();
            float rx = (float) -(d.x * left.x() + d.y * left.y() + d.z * left.z());
            float ry = (float) (d.x * up.x() + d.y * up.y() + d.z * up.z());
            float rz = (float) -(d.x * look.x() + d.y * look.y() + d.z * look.z());
            float len = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (len > 3.0F) { rx *= 3.0F / len; ry *= 3.0F / len; rz *= 3.0F / len; }
            else if (len < 0.001F) { rx = 0.0F; ry = 0.0F; rz = -1.0F; }
            s.relX = rx; s.relY = ry; s.relZ = rz;
        }

        var it = ENTRIES.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (!active.contains(e.getKey())) {
                if (e.getValue().session != null) e.getValue().session.cancel();
                it.remove();
            }
        }
    }

    private static double distance(SpeakerBlockEntity be, Vec3 cam) {
        return Math.sqrt(be.getBlockPos().distToCenterSqr(cam));
    }

    private static double range(SpeakerBlockEntity be) {
        return MIN_RANGE + (MAX_RANGE - MIN_RANGE) * (be.getVolume() / 100.0D);
    }

    public static void stop() {
        for (Entry e : ENTRIES.values()) if (e.session != null) e.session.cancel();
        ENTRIES.clear();
    }

    private static final class Session extends Thread {
        private static final int BUFFERS = 6;
        private static final int CHUNK = AudioStream.RATE * 2 / 20; // 50 ms of 16-bit mono

        private final String address;
        private final double start;
        private volatile boolean stop;
        volatile boolean loop;
        volatile float gain = 1.0F;
        volatile float relX, relY, relZ = -1.0F;
        private volatile AudioStream stream;

        Session(String address, double start) {
            super("CMM speaker sound");
            setDaemon(true);
            this.address = address;
            this.start = start;
        }

        void cancel() {
            stop = true;
            AudioStream s = stream;
            if (s != null) s.close();
        }

        private AudioStream open(String ffmpeg, String source, double at) throws IOException {
            AudioStream audio = new AudioStream(ffmpeg, source, at, true, 1);
            stream = audio;
            if (stop) audio.close();
            return audio;
        }

        @Override
        public void run() {
            int source = 0;
            int[] buffers = new int[BUFFERS];
            boolean ready = false;
            try {
                String ffmpeg = VideoTools.ffmpeg(msg -> {});
                String file = MediaResolver.resolve(address, 360, msg -> {}).audioUrl();
                if (stop) return;
                AudioStream audio = open(ffmpeg, file, start);
                if (stop) return;
                InputStream in = audio.pcm();

                source = AL10.alGenSources();
                AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
                AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0.0F);
                ArrayDeque<Integer> free = new ArrayDeque<>();
                for (int i = 0; i < BUFFERS; i++) { buffers[i] = AL10.alGenBuffers(); free.add(buffers[i]); }
                ready = true;
                byte[] chunk = new byte[CHUNK];
                ByteBuffer direct = BufferUtils.createByteBuffer(CHUNK);
                boolean eof = false;
                boolean fromZero = start <= 0.5D;
                boolean gotData = false;
                while (!stop) {
                    int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
                    while (processed-- > 0) free.add(AL10.alSourceUnqueueBuffers(source));
                    while (!free.isEmpty() && !eof && !stop) {
                        int n = in.readNBytes(chunk, 0, CHUNK);
                        n -= n % 2;
                        if (n <= 0) { eof = true; break; }
                        gotData = true;
                        direct.clear();
                        direct.put(chunk, 0, n).flip();
                        int id = free.poll();
                        AL10.alBufferData(id, AL10.AL_FORMAT_MONO16, direct, AudioStream.RATE);
                        AL10.alSourceQueueBuffers(source, id);
                    }
                    AL10.alSourcef(source, AL10.AL_GAIN, gain);
                    AL10.alSource3f(source, AL10.AL_POSITION, relX, relY, relZ);
                    int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
                    int queued = AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED);
                    if (state != AL10.AL_PLAYING && queued > 0) AL10.alSourcePlay(source);
                    if (eof && queued == 0) {
                        if (!loop || stop || (fromZero && !gotData)) break; // not looping, or nothing to play at all
                        // the song ended and loop is on: start again from the beginning
                        audio.close();
                        audio = open(ffmpeg, file, 0.0D);
                        if (stop) break;
                        in = audio.pcm();
                        eof = false;
                        fromZero = true;
                        gotData = false;
                    }
                    try { Thread.sleep(10L); } catch (InterruptedException e) { break; }
                }
            } catch (IOException | RuntimeException e) {
                if (!stop) KikoMod.LOGGER.warn("Speaker sound stopped: {}", e.toString());
            } finally {
                AudioStream s = stream;
                if (s != null) s.close();
                try {
                    if (ready) {
                        AL10.alSourceStop(source);
                        AL10.alSourcei(source, AL10.AL_BUFFER, 0);
                        AL10.alDeleteSources(source);
                        for (int b : buffers) if (b != 0) AL10.alDeleteBuffers(b);
                    }
                } catch (RuntimeException ignored) {}
            }
        }
    }
}
