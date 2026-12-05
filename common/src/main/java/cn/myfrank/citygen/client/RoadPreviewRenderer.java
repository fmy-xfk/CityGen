package cn.myfrank.citygen.client;

import cn.myfrank.citygen.items.RoadBuilderItem;
import cn.myfrank.citygen.items.RoadToolConfig;
import cn.myfrank.citygen.road.CurveData;
import cn.myfrank.citygen.road.RoadMath;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 道路建设工具的客户端预览：起点框、目标框、连接曲线和坐标/距离文字。
 *
 * <p>与 StationBuilder 的 RailBuilder 预览一样，在 {@code AFTER_ENTITIES} 阶段用
 * {@link RenderType#lines()} 绘制。平台模块只负责把渲染事件转进来。</p>
 */
public final class RoadPreviewRenderer {
    private static final int COLOR_LINE = 0xFFFF9632;
    private static final int COLOR_START = 0xFF33DD66;
    private static final int COLOR_TARGET = 0xFFFFD23F;

    private RoadPreviewRenderer() {
    }

    public static void render(PoseStack pose, Camera camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) {
            return;
        }
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof RoadBuilderItem)) {
            return;
        }
        RoadToolConfig config = RoadToolConfig.fromItem(stack);
        if (!config.hasStart()) {
            return;
        }

        Vec3 cameraPos = camera.getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        pose.pushPose();
        pose.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        drawBox(pose, lines, config.start, 0.2f, 0.87f, 0.4f, 0.9f);

        HitResult hit = minecraft.hitResult;
        BlockPos target = null;
        if (hit instanceof BlockHitResult blockHit) {
            target = blockHit.getBlockPos();
            if (!minecraft.level.getBlockState(target).canBeReplaced()) {
                target = target.relative(blockHit.getDirection());
            }
        }

        if (target != null && !target.equals(config.start)) {
            drawBox(pose, lines, target, 1.0f, 0.82f, 0.25f, 0.9f);
            CurveData curve = RoadMath.createCurve(
                    config.start, config.startAngle, target, RoadMath.playerYawToAngle(minecraft.player.getYRot()));
            drawCurve(pose, lines, curve, config.templateWidth);
            renderText(pose, camera, curve.getPosition(curve.getLength() / 2.0).add(0.0, 1.5, 0.0),
                    buffers, minecraft.font, buildText(config.start, target, curve.getLength()));
        } else {
            renderText(pose, camera, new Vec3(config.start.getX() + 0.5, config.start.getY() + 1.6,
                            config.start.getZ() + 0.5),
                    buffers, minecraft.font, List.of(Component.translatable(
                            "message.citygen.road.preview_start", config.start.toShortString()).getString()));
        }

        pose.popPose();
    }

    private static List<String> buildText(BlockPos start, BlockPos target, double length) {
        List<String> lines = new ArrayList<>();
        lines.add(Component.translatable("message.citygen.road.preview_start", start.toShortString()).getString());
        lines.add(Component.translatable("message.citygen.road.preview_target", target.toShortString()).getString());
        lines.add(Component.translatable("message.citygen.road.preview_delta",
                target.getX() - start.getX(),
                target.getY() - start.getY(),
                target.getZ() - start.getZ(),
                String.format(java.util.Locale.ROOT, "%.1f", length)).getString());
        return lines;
    }

    private static void drawCurve(PoseStack pose, VertexConsumer consumer, CurveData curve, int templateWidth) {
        Matrix4f matrix = pose.last().pose();
        double length = curve.getLength();
        int steps = Math.max(2, (int) Math.ceil(length * 2.0));
        double halfWidth = Math.max(0.0, (templateWidth - 1) / 2.0);

        Vec3 previousCenter = curve.getPosition(0.0);
        Vec3 previousLeft = null;
        Vec3 previousRight = null;
        if (templateWidth > 1) {
            Vec3 normal = normalAt(curve, 0.0);
            previousLeft = previousCenter.add(normal.scale(halfWidth));
            previousRight = previousCenter.subtract(normal.scale(halfWidth));
        }

        for (int i = 1; i <= steps; i++) {
            double s = length * i / steps;
            Vec3 center = curve.getPosition(s);
            line(consumer, matrix, previousCenter, center, 255, 150, 50, 230);
            previousCenter = center;

            if (templateWidth > 1) {
                Vec3 normal = normalAt(curve, s);
                Vec3 left = center.add(normal.scale(halfWidth));
                Vec3 right = center.subtract(normal.scale(halfWidth));
                line(consumer, matrix, previousLeft, left, 255, 255, 255, 140);
                line(consumer, matrix, previousRight, right, 255, 255, 255, 140);
                previousLeft = left;
                previousRight = right;
            }
        }
    }

    private static Vec3 normalAt(CurveData curve, double s) {
        Vec3 tangent = RoadMath.tangent(curve, s);
        return new Vec3(-tangent.z, 0.0, tangent.x).normalize();
    }

    private static void line(
            VertexConsumer consumer,
            Matrix4f matrix,
            Vec3 from,
            Vec3 to,
            int red,
            int green,
            int blue,
            int alpha
    ) {
        consumer.vertex(matrix, (float) from.x, (float) from.y + 0.5f, (float) from.z)
                .color(red, green, blue, alpha)
                .normal(0.0f, 1.0f, 0.0f)
                .endVertex();
        consumer.vertex(matrix, (float) to.x, (float) to.y + 0.5f, (float) to.z)
                .color(red, green, blue, alpha)
                .normal(0.0f, 1.0f, 0.0f)
                .endVertex();
    }

    private static void drawBox(
            PoseStack pose,
            VertexConsumer consumer,
            BlockPos pos,
            float red,
            float green,
            float blue,
            float alpha
    ) {
        LevelRenderer.renderLineBox(pose, consumer, new AABB(pos), red, green, blue, alpha);
    }

    private static void renderText(
            PoseStack pose,
            Camera camera,
            Vec3 worldPos,
            MultiBufferSource source,
            Font font,
            List<String> lines
    ) {
        pose.pushPose();
        pose.translate(worldPos.x, worldPos.y, worldPos.z);
        pose.mulPose(camera.rotation());
        float scale = 0.025f;
        pose.scale(-scale, -scale, scale);

        RenderSystem.disableDepthTest();
        int y = 0;
        for (String line : lines) {
            font.drawInBatch(line, -font.width(line) / 2.0f, y, 0xFFFFFFFF, false,
                    pose.last().pose(), source, Font.DisplayMode.NORMAL, 0, 0xF000F0);
            y += font.lineHeight + 1;
        }
        RenderSystem.enableDepthTest();
        pose.popPose();
    }
}
