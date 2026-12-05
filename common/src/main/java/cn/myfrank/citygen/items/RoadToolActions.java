package cn.myfrank.citygen.items;

import cn.myfrank.citygen.network.CityGenNetwork;
import cn.myfrank.citygen.preview.PreviewScene;
import cn.myfrank.citygen.road.RoadTemplate;
import cn.myfrank.citygen.road.RoadTemplateManager;
import cn.myfrank.citygen.road.RoadTemplateSummary;
import cn.myfrank.citygen.road.RoadBlockRole;
import cn.myfrank.citygen.road.RoadProfile;
import cn.myfrank.citygen.road.LaneDefinition;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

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
            BlockPos pos2,
            String surfaceBlock,
            String sidewalkBlock,
            String curbBlock,
            String markingBlock,
            String decorationBlock,
            int carriagewayWidth,
            int sidewalkLeftWidth,
            int sidewalkRightWidth,
            int laneCount,
            double laneWidth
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
        int templateWidth = Math.max(1, axis == Direction.Axis.X ? size.getZ() : size.getX());
        RoadProfile profile = new RoadProfile(carriagewayWidth, sidewalkLeftWidth,
                sidewalkRightWidth, laneCount, laneWidth);
        if (profile.totalWidth() != templateWidth) {
            player.displayClientMessage(Component.literal("车行道 + 左人行道 + 右人行道宽度必须等于模板宽度（" + templateWidth + "）"), false);
            return;
        }
        if (profile.laneCount() * profile.laneWidth() > profile.carriagewayWidth() + 1.0E-6) {
            player.displayClientMessage(Component.literal("所有车道宽度之和不能大于车行道宽度"), false);
            return;
        }
        Map<ResourceLocation, RoadBlockRole> roles = new LinkedHashMap<>();
        if (surfaceBlock == null || surfaceBlock.isBlank()) {
            player.displayClientMessage(Component.literal("请填写路面方块 ID，例如 minecraft:gray_concrete"), false);
            return;
        }
        if (!addRoles(roles, surfaceBlock, RoadBlockRole.ROAD_SURFACE)
                || !addRoles(roles, sidewalkBlock, RoadBlockRole.SIDEWALK)
                || !addRoles(roles, curbBlock, RoadBlockRole.CURB)
                || !addRoles(roles, markingBlock, RoadBlockRole.ROAD_MARKING)
                || !addRoles(roles, decorationBlock, RoadBlockRole.DECORATION)) {
            player.displayClientMessage(Component.literal("方块 ID 无效或尚未注册，请使用 namespace:block_name 格式"), false);
            return;
        }
        List<LaneDefinition> lanes = LaneDefinition.defaults(profile);
        RoadTemplate candidate = new RoadTemplate(name, structure, axis, roadType, roles, profile, lanes);
        java.util.Set<ResourceLocation> capturedBlocks = candidate.blocks().stream()
                .map(block -> BuiltInRegistries.BLOCK.getKey(block.state().getBlock()))
                .collect(java.util.stream.Collectors.toSet());
        for (Map.Entry<ResourceLocation, RoadBlockRole> entry : roles.entrySet()) {
            if (!capturedBlocks.contains(entry.getKey())) {
                player.displayClientMessage(Component.literal("所选方块 " + entry.getKey()
                        + " 不在当前模板选区内，请检查材料分类"), false);
                return;
            }
        }
        if (candidate.blocks().stream().noneMatch(block -> block.role() == RoadBlockRole.ROAD_SURFACE)) {
            player.displayClientMessage(Component.literal("模板中没有被分类为路面的方块，无法计算路口高度"), false);
            return;
        }
        if (profile.sidewalkLeftWidth() + profile.sidewalkRightWidth() > 0
                && roles.entrySet().stream().noneMatch(entry -> entry.getValue() == RoadBlockRole.SIDEWALK)) {
            player.displayClientMessage(Component.literal("设置了人行道宽度，请同时填写模板中实际使用的人行道方块 ID"), false);
            return;
        }

        RoadTemplate template = RoadTemplateManager.save(name, structure, axis, roadType,
                roles, profile, lanes);
        if (template == null) {
            player.displayClientMessage(
                    Component.translatable("message.citygen.template.save_failed", name), false);
            return;
        }
        player.displayClientMessage(Component.translatable("message.citygen.template.saved",
                template.name(), template.length(), template.width()), false);
    }

    /** 每个语义角色可指定多个方块 ID，以逗号、分号或空格分隔。 */
    private static boolean addRoles(Map<ResourceLocation, RoadBlockRole> roles, String blockNames, RoadBlockRole role) {
        if (blockNames == null || blockNames.isBlank()) return true;
        for (String blockName : blockNames.trim().split("[,;\\s]+")) {
            if (blockName.isBlank()) continue;
            ResourceLocation id = ResourceLocation.tryParse(blockName.trim());
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
            RoadBlockRole previous = roles.get(id);
            if (previous != null && previous != role) return false;
            roles.put(id, role);
        }
        return true;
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
        config.templateWidth = template.width();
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
