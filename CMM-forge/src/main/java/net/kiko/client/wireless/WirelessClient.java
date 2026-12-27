package net.kiko.client.wireless;

import net.kiko.wireless.WirelessBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Client-only entry point, called from the tuner through DistExecutor. */
public final class WirelessClient {

    private WirelessClient() {}

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof WirelessBlockEntity be) {
            mc.setScreen(new WirelessTunerScreen(pos, be));
        }
    }
}
