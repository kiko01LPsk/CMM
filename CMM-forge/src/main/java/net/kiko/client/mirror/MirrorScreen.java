package net.kiko.client.mirror;

import net.kiko.mirror.MirrorBlockEntity;
import net.kiko.mirror.MirrorNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Choose who shows up in the mirror. */
public class MirrorScreen extends Screen {

    private final BlockPos pos;
    private boolean players, others, room;

    public MirrorScreen(BlockPos pos, MirrorBlockEntity be) {
        super(Component.literal("Mirror"));
        this.pos = pos;
        this.players = be.showPlayers();
        this.others = be.showOthers();
        this.room = be.showRoom();
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = height / 2 - 40;
        addRenderableWidget(Button.builder(playersText(), b -> { players = !players; b.setMessage(playersText()); send(); })
                .bounds(cx - 100, top + 24, 200, 20).build());
        addRenderableWidget(Button.builder(othersText(), b -> { others = !others; b.setMessage(othersText()); send(); })
                .bounds(cx - 100, top + 48, 200, 20).build());
        addRenderableWidget(Button.builder(roomText(), b -> { room = !room; b.setMessage(roomText()); send(); })
                .bounds(cx - 100, top + 72, 200, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx - 100, top + 100, 200, 20).build());
    }

    private Component playersText() { return Component.literal("Players in the mirror: " + (players ? "On" : "Off")); }

    private Component othersText() { return Component.literal("Other creatures in the mirror: " + (others ? "On" : "Off")); }

    private Component roomText() { return Component.literal("Reflect the whole room: " + (room ? "On" : "Off")); }

    private void send() {
        MirrorNet.CHANNEL.sendToServer(new MirrorNet.Set(pos, players, others, room));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 40 + 8, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
