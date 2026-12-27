package net.kiko.client.speaker;

import net.kiko.speaker.SpeakerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Client-only entry point, called from SpeakerBlock through DistExecutor. */
public final class SpeakerClient {

    private SpeakerClient() {}

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof SpeakerBlockEntity be) {
            mc.setScreen(new SpeakerScreen(pos, be));
        }
    }
}
