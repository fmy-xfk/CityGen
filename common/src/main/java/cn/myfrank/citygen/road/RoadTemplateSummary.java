package cn.myfrank.citygen.road;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;

/** 可在客户端与服务端之间传输的道路模板元数据，不包含结构方块本体。 */
public record RoadTemplateSummary(
        String name,
        Direction.Axis axis,
        ResourceLocation roadType,
        int length,
        int width,
        int height,
        Map<ResourceLocation, Set<RoadBlockRole>> blockRoles,
        RoadProfile profile,
        List<LaneDefinition> lanes
) {
    public static final ResourceLocation DEFAULT_ROAD_TYPE = new ResourceLocation("citygen", "double_concrete");

    public RoadTemplateSummary {
        blockRoles = RoadBlockRoles.immutableCopy(blockRoles);
        profile = profile == null ? RoadProfile.defaults(width) : profile;
        lanes = lanes == null ? List.of() : List.copyOf(lanes);
    }

    public RoadTemplateSummary(String name, Direction.Axis axis, ResourceLocation roadType,
                               int length, int width, int height) {
        this(name, axis, roadType, length, width, height, Map.of(), RoadProfile.defaults(width), List.of());
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putString("axis", axis == Direction.Axis.X ? "x" : "z");
        tag.putString("road_type", roadType.toString());
        tag.putInt("length", length);
        tag.putInt("width", width);
        tag.putInt("height", height);
        tag.put("profile", profile.toNbt());

        ListTag roles = new ListTag();
        for (Map.Entry<ResourceLocation, Set<RoadBlockRole>> entry : blockRoles.entrySet()) {
            for (RoadBlockRole assignedRole : entry.getValue()) {
                CompoundTag role = new CompoundTag();
                role.putString("block", entry.getKey().toString());
                role.putString("role", assignedRole.name());
                roles.add(role);
            }
        }
        tag.put("block_roles", roles);
        ListTag laneList = new ListTag();
        for (LaneDefinition lane : lanes) laneList.add(lane.toNbt());
        tag.put("lanes", laneList);
        return tag;
    }

    public static RoadTemplateSummary fromNbt(CompoundTag tag) {
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("road_type"));
        int width = Math.max(1, tag.getInt("width"));
        Map<ResourceLocation, Set<RoadBlockRole>> roles = new LinkedHashMap<>();
        ListTag roleList = tag.getList("block_roles", Tag.TAG_COMPOUND);
        for (int i = 0; i < roleList.size(); i++) {
            CompoundTag role = roleList.getCompound(i);
            ResourceLocation block = ResourceLocation.tryParse(role.getString("block"));
            if (block != null) roles.computeIfAbsent(block, ignored -> EnumSet.noneOf(RoadBlockRole.class))
                    .add(RoadBlockRole.fromName(role.getString("role")));
        }
        List<LaneDefinition> lanes = new ArrayList<>();
        ListTag laneList = tag.getList("lanes", Tag.TAG_COMPOUND);
        for (int i = 0; i < laneList.size(); i++) lanes.add(LaneDefinition.fromNbt(laneList.getCompound(i)));
        return new RoadTemplateSummary(
                tag.getString("name"),
                "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z,
                type == null ? DEFAULT_ROAD_TYPE : type,
                Math.max(1, tag.getInt("length")), width,
                Math.max(1, tag.getInt("height")), roles,
                RoadProfile.fromNbt(tag.getCompound("profile"), width), lanes);
    }

    public static ListTag listToNbt(List<RoadTemplateSummary> summaries) {
        ListTag list = new ListTag();
        for (RoadTemplateSummary summary : summaries) list.add(summary.toNbt());
        return list;
    }

    public static List<RoadTemplateSummary> listFromNbt(CompoundTag parent, String key) {
        List<RoadTemplateSummary> result = new ArrayList<>();
        ListTag list = parent.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) result.add(fromNbt(list.getCompound(i)));
        return result;
    }
}
