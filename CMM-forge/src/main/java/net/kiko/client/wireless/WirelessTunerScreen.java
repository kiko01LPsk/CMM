package net.kiko.client.wireless;

import net.kiko.wireless.WirelessBlockEntity;
import net.kiko.wireless.WirelessNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Type a number (1 to 9999) for the wireless button or receiver. */
public class WirelessTunerScreen extends Screen {

    private final BlockPos pos;
    private final boolean receiver;
    private final int current;
    private EditBox box;

    public WirelessTunerScreen(BlockPos pos, WirelessBlockEntity be) {
        super(Component.literal("Wireless tuner"));
        this.pos = pos;
        this.receiver = be.isReceiver();
        this.current = be.getChannel();
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = height / 2 - 40;
        box = new EditBox(font, cx - 40, top + 34, 80, 20, Component.literal("Number"));
        box.setMaxLength(4);
        box.setFilter(s -> s.matches("\\d{0,4}"));
        box.setValue(current > 0 ? String.valueOf(current) : "");
        box.setHint(Component.literal("1 - 9999"));
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(Component.literal("Set"), b -> set(parse())).bounds(cx - 100, top + 62, 64, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Unpair"), b -> set(0)).bounds(cx - 32, top + 62, 64, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 36, top + 62, 64, 20).build());
    }

    private int parse() {
        try { return box.getValue().isEmpty() ? 0 : Integer.parseInt(box.getValue()); } catch (NumberFormatException e) { return 0; }
    }

    private void set(int channel) {
        WirelessNet.CHANNEL.sendToServer(new WirelessNet.SetChannel(pos, channel));
        super.onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) { set(parse()); return true; } // Enter
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int cx = width / 2;
        int top = height / 2 - 40;
        g.drawCenteredString(font, Component.literal("Wireless " + (receiver ? "receiver" : "button")), cx, top + 6, 0xFFFFFF);
        g.drawCenteredString(font, Component.literal(current > 0 ? "Paired on channel " + current : "Not paired yet"), cx, top + 20, 0xE0E0E0);
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, Component.literal("Buttons and receivers with the same number work together."), cx, top + 90, 0x909090);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
