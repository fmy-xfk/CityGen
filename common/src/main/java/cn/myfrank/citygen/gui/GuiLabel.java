package cn.myfrank.citygen.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public class GuiLabel extends GuiControl {
    private final Font textRenderer = Minecraft.getInstance().font;
    protected Component text;
    protected int foreColor = 0xFFFFFF;
    private int maxWidth;

    public GuiLabel(int x, int y, Component text) {
        super(x, y, 0, 0);
        setText(text);
    }

    public GuiLabel(Component text) {
        super(0, 0, 0, 0);
        setText(text);
    }

    public int getForeColor() { return foreColor; }
    public void setForeColor(int color) { foreColor = color; }

    /** Sets a wrapping width for labels placed inside narrow scroll-panel columns. */
    public void setMaxWidth(int maxWidth) {
        this.maxWidth = Math.max(0, maxWidth);
        updateSize();
    }

    public void setText(Component text) {
        this.text = text;
        updateSize();
    }

    private void updateSize() {
        if (maxWidth > 0) {
            w = maxWidth;
            h = Math.max(9, textRenderer.wordWrapHeight(text, maxWidth));
        } else {
            w = textRenderer.width(text);
            h = textRenderer.wordWrapHeight(text, w + 1);
        }
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (isVisible()) {
            if (maxWidth > 0) context.drawWordWrap(textRenderer, text, x, y, maxWidth, foreColor);
            else context.drawString(textRenderer, text, x, y, foreColor, false);
        }
    }
}
