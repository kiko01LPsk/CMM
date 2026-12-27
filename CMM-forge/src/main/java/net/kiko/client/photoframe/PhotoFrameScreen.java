package net.kiko.client.photoframe;

import net.kiko.photoframe.PhotoFrameBlock;
import net.kiko.photoframe.PhotoFrameBlockEntity;
import net.kiko.photoframe.PhotoNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Window of a photo frame: pick its shape and put a picture in (paste from the clipboard or choose a file). */
public class PhotoFrameScreen extends Screen {

    private final BlockPos pos;
    private final List<Button> shapeButtons = new ArrayList<>();
    private Button bgButton;

    private Component bgText() {
        PhotoFrameBlockEntity f = be();
        return Component.literal("Transparent parts: " + (f != null && f.isBlackBackground() ? "Black" : "White"));
    }
    private String message = "Ctrl+V pastes a picture you copied. PNG, JPG, GIF or BMP, up to 8 MB.";
    private volatile boolean busy;

    public PhotoFrameScreen(BlockPos pos) {
        super(Component.literal("Photo frame"));
        this.pos = pos;
    }

    private PhotoFrameBlockEntity be() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(pos) instanceof PhotoFrameBlockEntity be ? be : null;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = height / 2 - 62;
        shapeButtons.clear();
        for (int i = 0; i < 3; i++) {
            int shape = i;
            Button b = addRenderableWidget(Button.builder(Component.literal(PhotoFrameBlock.SHAPE_NAMES[i]), x ->
                    PhotoNet.CHANNEL.sendToServer(new PhotoNet.Action(pos, PhotoNet.ACT_SHAPE, shape))).bounds(cx - 150 + i * 102, top + 22, 96, 20).build());
            shapeButtons.add(b);
        }
        addRenderableWidget(Button.builder(Component.literal("Paste picture"), b -> paste()).bounds(cx - 150, top + 50, 148, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Choose file..."), b -> choose()).bounds(cx + 2, top + 50, 148, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Remove picture"), b ->
                PhotoNet.CHANNEL.sendToServer(new PhotoNet.Action(pos, PhotoNet.ACT_CLEAR, 0))).bounds(cx - 150, top + 74, 148, 20).build());
        bgButton = addRenderableWidget(Button.builder(bgText(), b -> {
            PhotoFrameBlockEntity f = be();
            boolean black = f != null && f.isBlackBackground();
            PhotoNet.CHANNEL.sendToServer(new PhotoNet.Action(pos, PhotoNet.ACT_BG, black ? 0 : 1));
            // show the change at once; the server confirms it a moment later
            if (f != null) f.setBlackBackground(!black);
            b.setMessage(bgText());
        }).bounds(cx + 2, top + 74, 148, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx - 50, top + 98, 100, 20).build());
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 86 && (mods & 2) != 0) { paste(); return true; } // Ctrl+V
        return super.keyPressed(key, scan, mods);
    }

    private void paste() {
        work("Reading the clipboard...", () -> {
            byte[] data = ClipboardImage.fromClipboard();
            if (data == null) throw new IllegalStateException("There is no picture on the clipboard. Copy one first (or use Choose file).");
            return data;
        });
    }

    private void choose() {
        work("Choose a picture in the window that opens...", () -> {
            String path = ClipboardImage.chooseFile();
            if (path == null || path.isBlank()) return null;
            return ClipboardImage.readFile(path);
        });
    }

    private interface Source { byte[] get() throws Exception; }

    private void work(String start, Source source) {
        if (busy) return;
        busy = true;
        message = start;
        Thread t = new Thread(() -> {
            String result;
            try {
                byte[] data = source.get();
                if (data == null) {
                    result = "";
                } else {
                    String[] box = new String[1];
                    Minecraft.getInstance().executeBlocking(() -> box[0] = PhotoUploader.start(pos, data));
                    result = box[0] == null ? "Sending the picture..." : box[0];
                }
            } catch (Exception e) {
                result = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            String shown = result;
            Minecraft.getInstance().execute(() -> { message = shown; busy = false; });
        }, "CMM photo picker");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int cx = width / 2;
        int top = height / 2 - 62;
        g.drawCenteredString(font, title, cx, top + 6, 0xFFFFFF);
        PhotoFrameBlockEntity be = be();
        if (be != null) {
            int current = be.getBlockState().getValue(PhotoFrameBlock.SHAPE);
            for (int i = 0; i < shapeButtons.size(); i++) shapeButtons.get(i).active = i != current;
        }
        super.render(g, mouseX, mouseY, partialTick);
        float progress = PhotoUploader.progress();
        String line = progress >= 0 ? "Sending... " + Math.round(progress * 100) + "%" : message;
        g.drawCenteredString(font, Component.literal(line), cx, top + 126, 0xE0E0E0);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
