package net.kiko.client.speaker;

import net.kiko.screen.video.VideoTools;
import net.kiko.speaker.SpeakerBlockEntity;
import net.kiko.speaker.SpeakerNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** The settings window of a speaker: the MP3 (file or link), the start delay in seconds, the volume and loop. */
public class SpeakerScreen extends Screen {

    private final BlockPos pos;
    private final String initialUrl;
    private final String initialDelay;
    private EditBox urlBox;
    private EditBox delayBox;
    private boolean loop;
    private int volume;
    private String message = "";

    public SpeakerScreen(BlockPos pos, SpeakerBlockEntity be) {
        super(Component.literal("Speaker"));
        this.pos = pos;
        this.loop = be.isLoop();
        this.volume = be.getVolume();
        this.initialUrl = be.getUrl();
        float seconds = be.getDelay() / 20.0F;
        this.initialDelay = seconds == Math.floor(seconds) ? String.valueOf((int) seconds) : String.format(Locale.ROOT, "%.1f", seconds);
    }

    private SpeakerBlockEntity be() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(pos) instanceof SpeakerBlockEntity be ? be : null;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = height / 2 - 62;

        urlBox = new EditBox(font, cx - 150, top + 22, 216, 20, Component.literal("MP3"));
        urlBox.setMaxLength(1024);
        urlBox.setValue(shown(initialUrl));
        urlBox.setHint(Component.literal("Pick an MP3 file or paste a link"));
        addRenderableWidget(urlBox);
        setInitialFocus(urlBox);
        addRenderableWidget(Button.builder(Component.literal("X"), b -> {
            urlBox.setValue("");
            message = "";
            setFocused(urlBox);
        }).bounds(cx + 70, top + 22, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("File..."), b -> pickFile())
                .bounds(cx + 94, top + 22, 56, 20).build());

        delayBox = new EditBox(font, cx + 40, top + 50, 50, 20, Component.literal("Delay"));
        delayBox.setMaxLength(6);
        delayBox.setFilter(s -> s.matches("\\d{0,3}(\\.\\d?)?"));
        delayBox.setValue(initialDelay);
        addRenderableWidget(delayBox);
        addRenderableWidget(Button.builder(loopText(), b -> {
            loop = !loop;
            b.setMessage(loopText());
        }).bounds(cx + 94, top + 50, 56, 20).build());

        addRenderableWidget(new AbstractSliderButton(cx - 150, top + 74, 300, 20, volumeText(), volume / 100.0D) {
            @Override
            protected void updateMessage() {
                volume = (int) Math.round(value * 100.0D);
                setMessage(volumeText());
            }

            @Override
            protected void applyValue() {
                volume = (int) Math.round(value * 100.0D);
            }
        });

        addRenderableWidget(Button.builder(Component.literal("Play"), b -> send(SpeakerNet.PLAY))
                .bounds(cx - 150, top + 98, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stop"), b -> send(SpeakerNet.STOP))
                .bounds(cx - 48, top + 98, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(cx + 54, top + 98, 96, 20).build());
    }

    /** A picked file is stored as a file: address; show the plain path in the box. */
    private static String shown(String url) {
        if (url.regionMatches(true, 0, "file:", 0, 5)) {
            try { return Path.of(java.net.URI.create(url)).toString(); } catch (RuntimeException ignored) {}
        }
        return url;
    }

    private void pickFile() {
        message = "Choose an MP3 in the window that opens...";
        Thread t = new Thread(() -> {
            try {
                String path = ask();
                if (path != null && !path.isBlank()) {
                    Minecraft.getInstance().execute(() -> { urlBox.setValue(path.trim()); message = "Picked. Press Play."; });
                }
            } catch (Exception e) {
                Minecraft.getInstance().execute(() -> message = "Could not open a file window: " + e.getMessage());
            }
        }, "CMM speaker file picker");
        t.setDaemon(true);
        t.start();
    }

    private static String ask() throws IOException, InterruptedException {
        if (VideoTools.WINDOWS) {
            String script = "Add-Type -AssemblyName System.Windows.Forms; "
                    + "$o = New-Object System.Windows.Forms.Form; $o.TopMost = $true; "
                    + "$f = New-Object System.Windows.Forms.OpenFileDialog; "
                    + "$f.Title = 'Pick an MP3'; "
                    + "$f.Filter = 'Sound files|*.mp3;*.ogg;*.wav;*.flac;*.m4a|All files|*.*'; "
                    + "if ($f.ShowDialog($o) -eq 'OK') { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8; Write-Output $f.FileName }";
            return run(List.of("powershell", "-NoProfile", "-STA", "-WindowStyle", "Hidden", "-Command", script));
        }
        if (VideoTools.MAC) {
            return run(List.of("osascript", "-e", "POSIX path of (choose file with prompt \"Pick an MP3\")"));
        }
        try {
            return run(List.of("zenity", "--file-selection", "--title=Pick an MP3"));
        } catch (IOException noZenity) {
            return run(List.of("kdialog", "--getopenfilename", System.getProperty("user.home"), "*.mp3 *.ogg *.wav *.flac *.m4a|Sound files"));
        }
    }

    private static String run(List<String> cmd) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(10, TimeUnit.MINUTES);
        String line = out.strip();
        int nl = line.indexOf('\n');
        return nl >= 0 ? line.substring(0, nl).strip() : line;
    }

    /** The address that is really sent: web links stay as typed, file paths become file: addresses. "" = nothing / not valid. */
    private String address() {
        String text = urlBox.getValue().trim();
        if (text.isEmpty()) return "";
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file:")) return text;
        try {
            Path p = Path.of(text.replace("\"", ""));
            if (Files.isRegularFile(p)) return p.toUri().toString();
        } catch (RuntimeException ignored) {}
        message = "That is not a link and no file exists at that path.";
        return "";
    }

    private int delayTicks() {
        try {
            String t = delayBox.getValue().trim();
            return t.isEmpty() ? 0 : Math.round(Float.parseFloat(t) * 20.0F);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void send(int action) {
        String url = address();
        if (action == SpeakerNet.PLAY && url.isEmpty()) return;
        if (url.isEmpty() && !urlBox.getValue().trim().isEmpty()) return; // not valid: keep what the speaker has
        message = "";
        SpeakerNet.CHANNEL.sendToServer(new SpeakerNet.Set(pos, url, delayTicks(), volume, loop, action));
    }

    private Component loopText() { return Component.literal("Loop: " + (loop ? "On" : "Off")); }

    private Component volumeText() { return Component.literal("Volume: " + volume + "%"); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        int cx = width / 2;
        int top = height / 2 - 62;
        g.drawCenteredString(font, title, cx, top + 6, 0xFFFFFF);
        g.drawString(font, "Start delay (seconds):", cx - 150, top + 56, 0xE0E0E0);
        super.render(g, mouseX, mouseY, partialTick);
        SpeakerBlockEntity be = be();
        String info = "Stopped";
        if (be != null && be.isPlaying() && Minecraft.getInstance().level != null) {
            long wait = be.getStartTick() + be.getDelay() - Minecraft.getInstance().level.getGameTime();
            info = wait > 0 ? String.format(Locale.ROOT, "Starts in %.1f s", wait / 20.0F) : "Playing";
        }
        g.drawCenteredString(font, Component.literal(info), cx, top + 124, 0xE0E0E0);
        g.drawCenteredString(font, Component.literal(message.isEmpty()
                        ? "A file only plays for players who have the same file. A redstone signal presses Play."
                        : message),
                cx, top + 138, message.isEmpty() ? 0x909090 : 0xFFD070);
    }

    /** Closing saves the settings (an empty box clears the speaker). */
    @Override
    public void onClose() {
        send(SpeakerNet.SAVE);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
