package cn.myfrank.citygen.items;

import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.preview.PreviewScene;
import cn.myfrank.citygen.road.RoadTemplate;
import cn.myfrank.citygen.road.RoadTemplateManager;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;

/**
 * 道路工具的服务端动作：打开 GUI、保存模板、选择模板、清除起点。
 */
public final class RoadToolActions {
    private RoadToolActions() {
    }

    public static void openTemplateScreen(ServerPlayer player, BlockPos pos1, BlockPos pos2) {
        List<RoadTemplateSummary> summaries = RoadTemplateManager.summaries();
        PreviewScene scene = PreviewScene.capture(player.serverLevel(), pos1, pos2);
        CityGenNetwork.sendToPlayer(player, CityGenNetwork.OPEN_TEMPLATE_SCREEN, CityGenNetwork.buf(buf -> {
            buf.writeBoolean(pos1 != null);
            if (pos1 != null) {
                buf.writeBlockPos(pos1);
            }
            buf.writeBoolean(pos2 != null);
            if (pos2 != null) {
                buf.writeBlockPos(pos2);
            }
            CompoundTag payload = new CompoundTag();
            payload.put("templates", RoadTemplateSummary.listToNbt(summaries));
            buf.writeNbt(payload);
            buf.writeNbt(scene.toNbt());
        }));
    }

    public static void openRoadBuilderScreen(ServerPlayer player, RoadToolConfig config) {
        List<RoadTemplateSummary> summaries = RoadTemplateManager.summaries();
        CityGenNetwork.sendToPlayer(player, CityGenNetwork.OPEN_ROAD_BUILDER, CityGenNetwork.buf(buf -> {
            CompoundTag payload = new CompoundTag();
            payload.put("templates", RoadTemplateSummary.listToNbt(summaries));
            buf.writeNbt(payload);
            buf.writeUtf(config.templateName == null ? "" : config.templateName);
            buf.writeBoolean(config.hasStart());
            if (config.hasStart()) {
                buf.writeBlockPos(config.start);
            }
        }));
    }

    public static void saveTemplate(
            ServerPlayer player,
            String name,
            String axisName,
            String roadTypeName,
            BlockPos pos1,
            BlockPos pos2
    ) {
        ServerLevel level = player.serverLevel();
        BlockPos min = new BlockPos(
                Math.min(pos1.getX(), pos2.getX()),
                Math.min(pos1.getY(), pos2.getY()),
                Math.min(pos1.getZ(), pos2.getZ()));
        BlockPos max = new BlockPos(
                Math.max(pos1.getX(), pos2.getX()),
                Math.max(pos1.getY(), pos2.getY()),
                Math.max(pos1.getZ(), pos2.getZ()));
        var size = new net.minecraft.core.Vec3i(
                max.getX() - min.getX() + 1,
                max.getY() - min.getY() + 1,
                max.getZ() - min.getZ() + 1);

        ResourceLocation roadType;
        try {
            roadType = new ResourceLocation(roadTypeName);
        } catch (ResourceLocationException exception) {
            roadType = RoadTemplateSummary.DEFAULT_ROAD_TYPE;
        }
        Direction.Axis axis = "x".equalsIgnoreCase(axisName) ? Direction.Axis.X : Direction.Axis.Z;

        StructureTemplate structure = new StructureTemplate();
        structure.fillFromWorld(level, min, size, false, null);
        RoadTemplate template = RoadTemplateManager.save(name, structure, axis, roadType);
        if (template == null) {
            player.displayClientMessage(
                    Component.translatable("message.citygen.template.save_failed", name), false);
            return;
        }
        player.displayClientMessage(Component.translatable("message.citygen.template.saved",
                template.name(), template.length(), template.width()), false);
    }

    public static void selectTemplate(ServerPlayer player, String name) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RoadBuilderItem)) {
            return;
        }
        RoadTemplate template = RoadTemplateManager.get(name).orElse(null);
        if (template == null) {
            player.displayClientMessage(
                    Component.translatable("message.citygen.template.missing", name), false);
            return;
        }
        RoadToolConfig config = RoadToolConfig.fromItem(stack);
        config.templateName = template.name();
        config.saveToItem(stack);
        player.displayClientMessage(Component.translatable("message.citygen.road.select",
                template.name(), template.roadType().toString()), false);
    }

    public static void clearStart(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RoadBuilderItem)) {
            return;
        }
        RoadToolConfig config = RoadToolConfig.fromItem(stack);
        config.clearStart();
        config.saveToItem(stack);
        player.displayClientMessage(Component.translatable("message.citygen.road.start_cleared"), false);
    }
}
