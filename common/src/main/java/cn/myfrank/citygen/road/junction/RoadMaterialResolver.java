package cn.myfrank.citygen.road.junction;

import cn.myfrank.citygen.road.RoadBlockRole;
import cn.myfrank.citygen.road.RoadSegment;
import cn.myfrank.citygen.road.RoadTemplate;
import cn.myfrank.citygen.road.RoadTemplateManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Set;

/** Resolves semantic materials from persisted segment metadata, with a template lookup for old saves. */
public final class RoadMaterialResolver {
    private RoadMaterialResolver() { }

    public static boolean hasRole(RoadSegment road, RoadBlockRole role) {
        return roles(road).values().stream().anyMatch(assigned -> assigned.contains(role));
    }

    public static BlockState state(RoadSegment road, RoadBlockRole role, BlockState fallback) {
        for (Map.Entry<ResourceLocation, Set<RoadBlockRole>> entry : roles(road).entrySet()) {
            if (entry.getValue().contains(role) && BuiltInRegistries.BLOCK.containsKey(entry.getKey())) {
                return BuiltInRegistries.BLOCK.get(entry.getKey()).defaultBlockState();
            }
        }
        return fallback;
    }

    public static int yOffset(RoadSegment road, RoadBlockRole role) {
        if (road == null) return 0;
        if (!road.blockRoles().isEmpty()) {
            return switch (role) {
                case BICYCLE_LANE -> road.bicycleLaneYOffset();
                case SIDEWALK -> road.sidewalkYOffset();
                case CURB -> road.curbYOffset();
                case ROAD_MARKING -> road.markingYOffset();
                case ROAD_SURFACE -> road.surfaceYOffset();
                default -> road.surfaceYOffset();
            };
        }
        return RoadTemplateManager.get(road.templateName())
                .map(template -> template.yOffsetForRole(role))
                .orElse(road.surfaceYOffset());
    }

    public static boolean isRoleBlock(RoadSegment road, net.minecraft.world.level.block.state.BlockState state,
                                      RoadBlockRole role) {
        if (road == null || state == null || state.isAir()) return false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return roles(road).getOrDefault(id, Set.of()).contains(role);
    }


    /**
     * True only when the block is exclusive to a visual role. Materials can intentionally
     * serve multiple semantic roles (for example road surface + bicycle lane); clearing a
     * marking must not delete those structural materials merely because the same block ID
     * was also assigned to ROAD_MARKING elsewhere in the template.
     */
    public static boolean isExclusiveRoleBlock(RoadSegment road,
                                               net.minecraft.world.level.block.state.BlockState state,
                                               RoadBlockRole role) {
        if (road == null || state == null || state.isAir()) return false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        Set<RoadBlockRole> assigned = roles(road).getOrDefault(id, Set.of());
        if (!assigned.contains(role)) return false;
        if (role == RoadBlockRole.ROAD_MARKING) {
            return !assigned.contains(RoadBlockRole.ROAD_SURFACE)
                    && !assigned.contains(RoadBlockRole.BICYCLE_LANE)
                    && !assigned.contains(RoadBlockRole.SIDEWALK)
                    && !assigned.contains(RoadBlockRole.CURB);
        }
        return true;
    }

    private static Map<ResourceLocation, Set<RoadBlockRole>> roles(RoadSegment road) {
        if (road == null) return Map.of();
        if (!road.blockRoles().isEmpty()) return road.blockRoles();
        return RoadTemplateManager.get(road.templateName())
                .map(RoadTemplate::blockRoles).orElse(Map.of());
    }
}
