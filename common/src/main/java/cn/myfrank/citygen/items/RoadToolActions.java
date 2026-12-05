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

    public record TemplateSaveResult(boolean success, Component message) { }

    public static TemplateSaveResult saveTemplate(
            ServerPlayer player,
            String name,
            String axisName,
            String roadTypeName,
            BlockPos pos1,
            BlockPos pos2,
            String surfaceBlock,
            String bicycleLaneBlock,
            String sidewalkBlock,
            String curbBlock,
            String markingPrimaryBlock,
            String markingSecondaryBlock,
            String markingTertiaryBlock,
            String decorationBlock,
            int carriagewayWidth,
            int bicycleLaneLeftWidth,
            int bicycleLaneRightWidth,
            int sidewalkLeftWidth,
            int sidewalkRightWidth,
            int laneCount,
            double laneWidth,
            int markingWidth
    ) {
        if (name == null || name.isBlank()) {
            return failure("message.citygen.template.name_required");
        }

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
            return failure("message.citygen.template.invalid_road_type", roadTypeName);
        }
        Direction.Axis axis = "x".equalsIgnoreCase(axisName) ? Direction.Axis.X : Direction.Axis.Z;

        StructureTemplate structure = new StructureTemplate();
        structure.fillFromWorld(level, min, size, false, null);
        RoadProfile profile = new RoadProfile(carriagewayWidth, bicycleLaneLeftWidth,
                bicycleLaneRightWidth, sidewalkLeftWidth, sidewalkRightWidth,
                laneCount, laneWidth, markingWidth);

        if (profile.laneCount() * profile.laneWidth() > profile.carriagewayWidth() + 1.0E-6) {
            return failure("message.citygen.template.lane_width_exceeds_carriageway",
                    profile.laneCount(), profile.laneWidth(), profile.carriagewayWidth());
        }

        Map<ResourceLocation, java.util.Set<RoadBlockRole>> roles = new LinkedHashMap<>();
        java.util.Set<ResourceLocation> capturedBlocks = structureBlockIds(structure);

        Component error;
        if ((error = addRole(roles, surfaceBlock, RoadBlockRole.ROAD_SURFACE,
                Component.translatable("gui.citygen.template.role_surface"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, bicycleLaneBlock, RoadBlockRole.BICYCLE_LANE,
                Component.translatable("gui.citygen.template.role_bicycle_lane"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, sidewalkBlock, RoadBlockRole.SIDEWALK,
                Component.translatable("gui.citygen.template.role_sidewalk"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, curbBlock, RoadBlockRole.CURB,
                Component.translatable("gui.citygen.template.role_curb"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, markingPrimaryBlock, RoadBlockRole.ROAD_MARKING,
                Component.translatable("gui.citygen.template.role_marking_primary"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, markingSecondaryBlock, RoadBlockRole.ROAD_MARKING,
                Component.translatable("gui.citygen.template.role_marking_secondary"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, markingTertiaryBlock, RoadBlockRole.ROAD_MARKING,
                Component.translatable("gui.citygen.template.role_marking_tertiary"), capturedBlocks)) != null) return failed(error);
        if ((error = addRole(roles, decorationBlock, RoadBlockRole.DECORATION,
                Component.translatable("gui.citygen.template.role_decoration"), capturedBlocks)) != null) return failed(error);

        if (surfaceBlock == null || surfaceBlock.isBlank()) {
            return failure("message.citygen.template.required_role_missing",
                    Component.translatable("gui.citygen.template.role_surface"));
        }
        if (profile.bicycleLaneLeftWidth() + profile.bicycleLaneRightWidth() > 0
                && (bicycleLaneBlock == null || bicycleLaneBlock.isBlank())) {
            return failure("message.citygen.template.required_role_missing",
                    Component.translatable("gui.citygen.template.role_bicycle_lane"));
        }
        if (profile.sidewalkLeftWidth() + profile.sidewalkRightWidth() > 0
                && (sidewalkBlock == null || sidewalkBlock.isBlank())) {
            return failure("message.citygen.template.required_role_missing",
                    Component.translatable("gui.citygen.template.role_sidewalk"));
        }

        List<LaneDefinition> lanes = LaneDefinition.defaults(profile);
        RoadTemplate candidate = new RoadTemplate(name, structure, axis, roadType, roles, profile, lanes);
        if (candidate.blocks().stream().noneMatch(block -> block.hasRole(RoadBlockRole.ROAD_SURFACE))) {
            return failure("message.citygen.template.role_not_found_in_selection",
                    Component.translatable("gui.citygen.template.role_surface"));
        }
        if (profile.bicycleLaneLeftWidth() + profile.bicycleLaneRightWidth() > 0
                && candidate.blocks().stream().noneMatch(block -> block.hasRole(RoadBlockRole.BICYCLE_LANE))) {
            return failure("message.citygen.template.role_not_found_in_selection",
                    Component.translatable("gui.citygen.template.role_bicycle_lane"));
        }
        if (profile.sidewalkLeftWidth() + profile.sidewalkRightWidth() > 0
                && candidate.blocks().stream().noneMatch(block -> block.hasRole(RoadBlockRole.SIDEWALK))) {
            return failure("message.citygen.template.role_not_found_in_selection",
                    Component.translatable("gui.citygen.template.role_sidewalk"));
        }

        RoadTemplate template = RoadTemplateManager.save(name, structure, axis, roadType,
                roles, profile, lanes);
        if (template == null) {
            return failure("message.citygen.template.save_failed", name);
        }
        return new TemplateSaveResult(true, Component.translatable("message.citygen.template.saved",
                template.name(), template.length(), template.width()));
    }

    private static TemplateSaveResult failure(String key, Object... args) {
        return new TemplateSaveResult(false, Component.translatable(key, args));
    }

    private static TemplateSaveResult failed(Component message) {
        return new TemplateSaveResult(false, message);
    }

    private static java.util.Set<ResourceLocation> structureBlockIds(StructureTemplate structure) {
        RoadTemplate unclassified = new RoadTemplate("validation", structure,
                Direction.Axis.X, RoadTemplateSummary.DEFAULT_ROAD_TYPE);
        return unclassified.blocks().stream()
                .map(block -> BuiltInRegistries.BLOCK.getKey(block.state().getBlock()))
                .collect(java.util.stream.Collectors.toSet());
    }

    /** Validate one GUI role slot and report the exact slot and block that failed. */
    private static Component addRole(Map<ResourceLocation, java.util.Set<RoadBlockRole>> roles,
                                     String blockName,
                                     RoadBlockRole role,
                                     Component roleName,
                                     java.util.Set<ResourceLocation> capturedBlocks) {
        if (blockName == null || blockName.isBlank()) return null;
        for (String token : blockName.trim().split("[,;\\s]+")) {
            if (token.isBlank()) continue;
            ResourceLocation id = ResourceLocation.tryParse(token.trim());
            if (id == null) {
                return Component.translatable("message.citygen.template.invalid_block_id", roleName, token);
            }
            if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                return Component.translatable("message.citygen.template.unknown_block", roleName, id.toString());
            }
            var block = BuiltInRegistries.BLOCK.get(id);
            if (!(block.asItem() instanceof net.minecraft.world.item.BlockItem)) {
                return Component.translatable("message.citygen.template.no_block_item", roleName, id.toString());
            }
            if (!capturedBlocks.contains(id)) {
                Component displayName = Component.translatable(block.asItem().getDescriptionId());
                return Component.translatable("message.citygen.template.block_not_in_selection",
                        roleName, displayName, id.toString());
            }
            // Material roles are intentionally many-to-many. The same BlockState can be
            // used for motorway surface and bicycle lane, for example.
            roles.computeIfAbsent(id, ignored -> new java.util.LinkedHashSet<>()).add(role);
        }
        return null;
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
