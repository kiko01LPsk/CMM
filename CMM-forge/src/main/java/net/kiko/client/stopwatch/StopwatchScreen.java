package net.kiko.client.stopwatch;

import net.kiko.stopwatch.StopwatchSpeed;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Menu to set your walking speed: a slider (0.1 to 10) and quick buttons. 1 is normal. */
public class StopwatchScreen extends Screen {

    private float speed;
    private SpeedSlider slider;

    public StopwatchScreen(float current) {
        super(Component.literal("Stopwatch"));
        this.speed = snap(current);
    }

    private static float snap(float v) {
        return Math.max(StopwatchSpeed.MIN, Math.min(StopwatchSpeed.MAX, Math.round(v * 20.0F) / 20.0F));
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int top = height / 2 - 40;
        slider = addRenderableWidget(new SpeedSlider(cx - 100, top + 20, 200, 20));
        int[] x = {-100, -50, 0, 50};
        float[] preset = {0.5F, 1.0F, 2.0F, 3.0F};
        for (int i = 0; i < preset.length; i++) {
            float p = preset[i];
            addRenderableWidget(Button.builder(Component.literal(fmt(p) + "x"), b -> setSpeed(p, true))
                    .bounds(cx + x[i], top + 46, 48, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Reset (1x)"), b -> setSpeed(1.0F, true))
                .bounds(cx - 100, top + 74, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(cx + 2, top + 74, 98, 20).build());
    }

    private void setSpeed(float v, boolean updateSlider) {
        speed = snap(v);
        if (updateSlider && slider != null) slider.set(speed);
        send();
    }

    private void send() {
        StopwatchSpeed.CHANNEL.sendToServer(new StopwatchSpeed.SetSpeed(speed));
    }

    private static String fmt(float v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 2 - 56, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private final class SpeedSlider extends AbstractSliderButton {
        SpeedSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), toValue(speed));
            updateMessage();
        }

        private static double toValue(float s) {
            return (s - StopwatchSpeed.MIN) / (StopwatchSpeed.MAX - StopwatchSpeed.MIN);
        }

        void set(float s) {
            value = toValue(s);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            float s = snap((float) (StopwatchSpeed.MIN + value * (StopwatchSpeed.MAX - StopwatchSpeed.MIN)));
            setMessage(Component.literal("Speed: " + fmt(s) + "x"));
        }

        @Override
        protected void applyValue() {
            speed = snap((float) (StopwatchSpeed.MIN + value * (StopwatchSpeed.MAX - StopwatchSpeed.MIN)));
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            send();
        }
    }
}
