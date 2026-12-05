package cn.myfrank.citygen.road;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Many-to-many semantic assignments: one block type may serve several road roles. */
public final class RoadBlockRoles {
    private RoadBlockRoles() { }

    public static Map<ResourceLocation, Set<RoadBlockRole>> immutableCopy(
            Map<ResourceLocation, ? extends Set<RoadBlockRole>> source) {
        if (source == null || source.isEmpty()) return Map.of();
        Map<ResourceLocation, Set<RoadBlockRole>> copy = new LinkedHashMap<>();
        source.forEach((block, roles) -> {
            if (block == null || roles == null || roles.isEmpty()) return;
            EnumSet<RoadBlockRole> set = EnumSet.copyOf(roles);
            copy.put(block, Collections.unmodifiableSet(set));
        });
        return Collections.unmodifiableMap(copy);
    }

    public static boolean hasRole(Map<ResourceLocation, Set<RoadBlockRole>> assignments,
                                  ResourceLocation block, RoadBlockRole role) {
        return assignments != null && assignments.getOrDefault(block, Set.of()).contains(role);
    }

    public static List<ResourceLocation> blocksForRole(
            Map<ResourceLocation, Set<RoadBlockRole>> assignments, RoadBlockRole role) {
        if (assignments == null || assignments.isEmpty()) return List.of();
        List<ResourceLocation> result = new ArrayList<>();
        assignments.forEach((block, roles) -> {
            if (roles != null && roles.contains(role)) result.add(block);
        });
        return List.copyOf(result);
    }
}
