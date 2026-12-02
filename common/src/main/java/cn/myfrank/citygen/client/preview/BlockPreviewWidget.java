package cn.myfrank.citygen.client.preview;

import cn.myfrank.citygen.gui.GuiControl;
import cn.myfrank.citygen.preview.PreviewScene;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;

/**
 * 把 {@link BlockPreviewRenderer} 包成可放进 GuiPanel 布局的控件。
 *
 * <p>以后任何需要“真实方块预览”的界面都可以直接 new 一个并调用
 * {@link #setScene(PreviewScene)}，不用再关心离屏渲染、相机与贴图。</p>
 */
public class BlockPreviewWidget extends GuiControl {
    private final BlockPreviewRenderer renderer = new BlockPreviewRenderer();
    private PreviewScene scene = PreviewScene.empty();
    private Direction.Axis axis = Direction.Axis.X;

    public BlockPreviewWidget(int width, int height) {
        super(0, 0, width, height);
    }

    public void setScene(PreviewScene scene) {
        this.scene = scene == null ? PreviewScene.empty() : scene;
    }

    public void setAxis(Direction.Axis axis) {
        this.axis = axis == null ? Direction.Axis.X : axis;
    }

    /** 释放离屏帧缓冲；界面重建或关闭时调用。 */
    public void dispose() {
        renderer.close();
    }

    @Override
    public void render(GuiGraphics context, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) {
            return;
        }
        renderer.render(context, Minecraft.getInstance().font, x, y, w, h, scene, axis);
    }
}
