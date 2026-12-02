package cn.myfrank.citygen.client.preview;

import cn.myfrank.citygen.preview.PreviewScene;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * 把 {@link PreviewScene} 渲染成一张带材质的方块预览图，再贴到 GUI 上。
 *
 * <p>实现方式：先绑定一个离屏 {@link TextureTarget}，用透视相机和原版
 * {@code BlockRenderDispatcher#renderSingleBlock} 把方块按真实模型/贴图/深度渲染进去，
 * 然后把颜色纹理作为一张贴图画到界面上。这样玩家看到的就是和游戏内一致的立方体，
 * 遮挡由深度缓冲保证，不需要手写排序和面剔除。</p>
 *
 * <p>渲染结果按 {@link PreviewScene} 实例和控件尺寸缓存；只有换模板或改尺寸才会重绘，
 * 轴箭头是 2D 叠加层，切换方向不需要重绘场景。</p>
 */
public final class BlockPreviewRenderer {
    private static final int COLOR_BACKGROUND = 0xFF0E1217;
    private static final int COLOR_BORDER = 0xFF3A4552;
    private static final int COLOR_TEXT = 0xFFB8C4D0;
    private static final int COLOR_X = 0xCCFF5B5B;
    private static final int COLOR_Z = 0xCC5BA8FF;

    private TextureTarget target;
    private int targetWidth;
    private int targetHeight;
    private PreviewScene renderedScene;
    private final Matrix4f viewProjection = new Matrix4f();

    public void render(
            GuiGraphics context,
            Font font,
            int x,
            int y,
            int width,
            int height,
            PreviewScene scene,
            Direction.Axis axis
    ) {
        if (width <= 8 || height <= 8) {
            return;
        }
        int textureWidth = Math.min(1024, Math.max(64, width * 2));
        int textureHeight = Math.min(1024, Math.max(64, height * 2));

        if (target == null || targetWidth != textureWidth || targetHeight != textureHeight) {
            if (target != null) {
                target.destroyBuffers();
            }
            target = new TextureTarget(textureWidth, textureHeight, true, false);
            target.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            target.setFilterMode(GL11.GL_NEAREST);
            targetWidth = textureWidth;
            targetHeight = textureHeight;
            renderedScene = null;
        }

        if (scene != null && !scene.isEmpty() && renderedScene != scene) {
            // 先把之前批处理中的 GUI 内容画掉，避免它们被 endBatch 带进离屏帧缓冲
            context.flush();
            renderScene(scene, textureWidth, textureHeight);
            renderedScene = scene;
        }

        // FBO 渲染期间需要关闭 GL scissor；这里先压入本控件的矩形，结束时会恢复父级裁剪
        context.enableScissor(x, y, x + width, y + height);
        context.fill(x, y, x + width, y + height, COLOR_BACKGROUND);
        // 背景先画掉，保证随后直接绘制的贴图在它上面
        context.flush();

        if (scene == null || scene.isEmpty()) {
            context.drawString(font, Component.translatable("gui.citygen.preview.empty"),
                    x + 6, y + 6, COLOR_TEXT, false);
            context.disableScissor();
            return;
        }

        blitTexture(context, x, y, width, height);
        drawAxes(context, x, y, width, height, scene, axis);

        String dimensions = scene.sizeX() + " x " + scene.sizeY() + " x " + scene.sizeZ();
        context.drawString(font, dimensions, x + 5, y + height - 11, COLOR_TEXT, false);
        if (scene.truncated()) {
            context.drawString(font, Component.translatable("gui.citygen.preview.truncated"),
                    x + 5, y + 5, 0xFFFFC857, false);
        }

        context.disableScissor();
    }

    public void close() {
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
        renderedScene = null;
    }

    private void renderScene(PreviewScene scene, int width, int height) {
        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());

        RenderSystem.disableScissor();
        target.bindWrite(true);
        RenderSystem.clearColor(0.0f, 0.0f, 0.0f, 0.0f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        float centerX = scene.sizeX() / 2.0f;
        float centerY = scene.sizeY() / 2.0f;
        float centerZ = scene.sizeZ() / 2.0f;
        float radius = (float) Math.sqrt(centerX * centerX + centerY * centerY + centerZ * centerZ) + 1.0f;
        float fov = 30.0f;
        float distance = radius / (float) Math.sin(Math.toRadians(fov / 2.0)) * 0.80f;

        Matrix4f projection = new Matrix4f().perspective(
                (float) Math.toRadians(fov),
                (float) width / height,
                0.05f,
                distance * 4.0f);
        Matrix4f view = new Matrix4f()
                .translate(0.0f, 0.0f, -distance)
                .rotateX((float) Math.toRadians(-22.0))
                .rotateY((float) Math.toRadians(-30.0))
                .translate(-centerX, -centerY, -centerZ);

        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.last().pose().set(view);
        RenderSystem.applyModelViewMatrix();

        minecraft.gameRenderer.lightTexture().turnOnLightLayer();
        PoseStack blockPose = new PoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        for (PreviewScene.Block block : scene.blocks()) {
            BlockState state = Block.stateById(block.stateId());
            if (state.isAir()) {
                continue;
            }
            blockPose.pushPose();
            blockPose.translate(block.x(), block.y(), block.z());
            minecraft.getBlockRenderer().renderSingleBlock(
                    state, blockPose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            blockPose.popPose();
        }
        buffers.endBatch();
        minecraft.gameRenderer.lightTexture().turnOffLightLayer();

        modelView.popPose();
        RenderSystem.applyModelViewMatrix();

        mainTarget.bindWrite(true);
        RenderSystem.setProjectionMatrix(savedProjection, VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();

        viewProjection.set(projection).mul(view);
    }

    private void blitTexture(GuiGraphics context, int x, int y, int width, int height) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();

        Matrix4f matrix = context.pose().last().pose();
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // 保持 Minecraft GUI 中 RenderTarget 预览原有的 UV 方向，避免整个模型上下颠倒。
        // 箭头投影在 project() 中单独适配这套屏幕坐标，不通过翻转整张模型纹理来对齐。
        builder.vertex(matrix, x, y + height, 0.0f).uv(0.0f, 1.0f).endVertex();
        builder.vertex(matrix, x + width, y + height, 0.0f).uv(1.0f, 1.0f).endVertex();
        builder.vertex(matrix, x + width, y, 0.0f).uv(1.0f, 0.0f).endVertex();
        builder.vertex(matrix, x, y, 0.0f).uv(0.0f, 0.0f).endVertex();
        Tesselator.getInstance().end();
    }

    /**
     * 只绘制当前选中的模板坐标轴。箭头端点直接取对应世界坐标轴上的两点，
     * 再通过与方块预览相同的 view-projection 矩阵投影，因此箭头始终与模型的
     * X/Z 方向平行，不会把 X、Z 标签画到另一条轴上。
     */
    private void drawAxes(
            GuiGraphics context,
            int x,
            int y,
            int width,
            int height,
            PreviewScene scene,
            Direction.Axis selected
    ) {
        double axisY = scene.sizeY() + 0.01;
        float[] start;
        float[] end;
        char label;
        int color;

        if (selected == Direction.Axis.X) {
            // X 轴：固定 Z，沿模型 X 方向贯穿预览区域。
            start = project(0.2, axisY, scene.sizeZ() / 2.0, x, y, width, height);
            end = project(scene.sizeX() + 0.5, axisY, scene.sizeZ() / 2.0, x, y, width, height);
            label = 'X';
            color = COLOR_X;
        } else if (selected == Direction.Axis.Z) {
            // Z 轴：固定 X，沿模型 Z 方向贯穿预览区域。
            start = project(scene.sizeX() / 2.0, axisY, 0.2, x, y, width, height);
            end = project(scene.sizeX() / 2.0, axisY, scene.sizeZ() + 0.5, x, y, width, height);
            label = 'Z';
            color = COLOR_Z;
        } else {
            return;
        }

        drawArrow(context, start, end, label, color);
    }

    private void drawArrow(
            GuiGraphics context,
            float[] start,
            float[] end,
            char label,
            int color
    ) {
        if (start == null || end == null) {
            return;
        }
        int thickness = 3;

        drawThickLine(context, start[0], start[1], end[0], end[1], thickness, color);

        double dx = end[0] - start[0];
        double dy = end[1] - start[1];
        double length = Math.max(0.001, Math.hypot(dx, dy));
        double ux = dx / length;
        double uy = dy / length;
        double baseX = end[0] - ux * 8.0;
        double baseY = end[1] - uy * 8.0;
        double perpX = -uy * 4.0;
        double perpY = ux * 4.0;
        drawThickLine(context, (float) (baseX + perpX), (float) (baseY + perpY), end[0], end[1], thickness, color);
        drawThickLine(context, (float) (baseX - perpX), (float) (baseY - perpY), end[0], end[1], thickness, color);

        // Z 标签容易和箭头尖端重合：沿箭头法线额外偏移一点，
        // 让文字始终落在箭头侧边，而不是压在箭头线条上。
        double labelX = end[0] + 4.0;
        double labelY = end[1] - 6.0;
        if (label == 'Z') {
            labelX += -uy * 8.0;
            labelY += ux * 8.0;
        }
        context.drawString(Minecraft.getInstance().font, String.valueOf(label),
                (int) Math.round(labelX), (int) Math.round(labelY), color, true);
    }

    private float[] project(double x, double y, double z, int screenX, int screenY, int width, int height) {
        Vector4f point = new Vector4f((float) x, (float) y, (float) z, 1.0f);
        point.mul(viewProjection);
        if (point.w <= 0.0001f) {
            return null;
        }
        float ndcX = point.x / point.w;
        float ndcY = point.y / point.w;
        return new float[]{
                screenX + (ndcX * 0.5f + 0.5f) * width,
                // 预览贴图沿用原先的 GUI UV 朝向，因此叠加箭头的 Y 投影也要与之匹配。
                screenY + (ndcY * 0.5f + 0.5f) * height
        };
    }

    private static void drawThickLine(
            GuiGraphics context,
            float x1,
            float y1,
            float x2,
            float y2,
            int thickness,
            int color
    ) {
        int steps = (int) Math.ceil(Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        if (steps <= 0) {
            return;
        }
        for (int i = 0; i <= steps; i++) {
            float t = (float) i / steps;
            int px = Math.round(x1 + (x2 - x1) * t);
            int py = Math.round(y1 + (y2 - y1) * t);
            context.fill(px - thickness / 2, py - thickness / 2,
                    px + thickness / 2 + 1, py + thickness / 2 + 1, color);
        }
    }
}
