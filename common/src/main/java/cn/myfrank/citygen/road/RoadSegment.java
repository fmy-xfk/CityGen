package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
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
import java.util.UUID;

/**
 * A built road. The exact adaptive geometry samples and semantic template metadata are persisted
 * so junction generation can reproduce the same footprint after world reload.
 */
public record RoadSegment(
        UUID id,
        String templateName,
        ResourceLocation roadType,
        Direction.Axis axis,
        int width,
        double length,
        BlockPos start,
        BlockPos end,
        List<BlockPos> path,
        RoadProfile profile,
        int surfaceYOffset,
        int maxBlockYOffset,
        List<RoadPoint> geometryPath,
        boolean exactSweepGeometry,
        Map<ResourceLocation, Set<RoadBlockRole>> blockRoles,
        List<LaneDefinition> lanes,
        int sidewalkYOffset,
        int curbYOffset,
        int markingYOffset,
        int bicycleLaneYOffset,
        List<Integer> roadMarkingTracks
) {
    public RoadSegment {
        path = path == null ? List.of() : List.copyOf(path);
        profile = profile == null ? RoadProfile.defaults(width) : profile;
        geometryPath = geometryPath == null || geometryPath.isEmpty()
                ? path.stream().map(pos -> new RoadPoint(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5)).toList()
                : List.copyOf(geometryPath);
        blockRoles = RoadBlockRoles.immutableCopy(blockRoles);
        lanes = lanes == null ? List.of() : List.copyOf(lanes);
        roadMarkingTracks = roadMarkingTracks == null ? List.of()
                : roadMarkingTracks.stream().distinct().sorted().toList();
    }

    /** Compatibility constructor for the P4-P6 segment format. */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, int maxBlockYOffset,
                       List<RoadPoint> geometryPath, boolean exactSweepGeometry,
                       Map<ResourceLocation, Set<RoadBlockRole>> blockRoles, List<LaneDefinition> lanes,
                       int sidewalkYOffset, int curbYOffset, int markingYOffset) {
        this(id, templateName, roadType, axis, width, length, start, end, path, profile,
                surfaceYOffset, maxBlockYOffset, geometryPath, exactSweepGeometry, blockRoles, lanes,
                sidewalkYOffset, curbYOffset, markingYOffset, surfaceYOffset, List.of());
    }

    /** Compatibility constructor for the previous full P4-P6 canonical shape. */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, int maxBlockYOffset,
                       List<RoadPoint> geometryPath, boolean exactSweepGeometry,
                       Map<ResourceLocation, Set<RoadBlockRole>> blockRoles, List<LaneDefinition> lanes,
                       int sidewalkYOffset, int curbYOffset, int markingYOffset, int bicycleLaneYOffset) {
        this(id, templateName, roadType, axis, width, length, start, end, path, profile,
                surfaceYOffset, maxBlockYOffset, geometryPath, exactSweepGeometry, blockRoles, lanes,
                sidewalkYOffset, curbYOffset, markingYOffset, bicycleLaneYOffset, List.of());
    }

    /** Compatibility constructor for the P1-P3 segment format. */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, int maxBlockYOffset,
                       List<RoadPoint> geometryPath, boolean exactSweepGeometry) {
        this(id, templateName, roadType, axis, width, length, start, end, path, profile,
                surfaceYOffset, maxBlockYOffset, geometryPath, exactSweepGeometry,
                Map.of(), LaneDefinition.defaults(profile == null ? RoadProfile.defaults(width) : profile),
                surfaceYOffset, surfaceYOffset, surfaceYOffset, surfaceYOffset, List.of());
    }

    /** Compatibility constructor for earlier P1-P3 callers. */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, int maxBlockYOffset,
                       List<RoadPoint> geometryPath) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, maxBlockYOffset, geometryPath, false);
    }

    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, List<RoadPoint> geometryPath) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, surfaceYOffset, geometryPath, false);
    }

    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, surfaceYOffset, null, false);
    }

    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                RoadProfile.defaults(width), 0, 0, null, false);
    }

    public double geometryLength() {
        double total = 0.0;
        for (int i = 0; i + 1 < geometryPath.size(); i++) {
            RoadPoint a = geometryPath.get(i);
            RoadPoint b = geometryPath.get(i + 1);
            total += Math.hypot(b.x() - a.x(), b.z() - a.z());
        }
        return total;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putString("template", templateName);
        tag.putString("road_type", roadType.toString());
        tag.putString("axis", axis == Direction.Axis.X ? "x" : "z");
        tag.putInt("width", width);
        tag.putDouble("length", length);
        tag.putLong("start", start.asLong());
        tag.putLong("end", end.asLong());
        tag.put("profile", profile.toNbt());
        tag.putInt("surface_y_offset", surfaceYOffset);
        tag.putInt("max_block_y_offset", maxBlockYOffset);
        tag.putBoolean("exact_sweep_geometry", exactSweepGeometry);
        tag.putInt("sidewalk_y_offset", sidewalkYOffset);
        tag.putInt("curb_y_offset", curbYOffset);
        tag.putInt("marking_y_offset", markingYOffset);
        tag.putInt("bicycle_lane_y_offset", bicycleLaneYOffset);
        ListTag markingTracks = new ListTag();
        for (int track : roadMarkingTracks) markingTracks.add(net.minecraft.nbt.IntTag.valueOf(track));
        tag.put("road_marking_tracks", markingTracks);

        ListTag roleList = new ListTag();
        for (Map.Entry<ResourceLocation, Set<RoadBlockRole>> entry : blockRoles.entrySet()) {
            for (RoadBlockRole assignedRole : entry.getValue()) {
                CompoundTag value = new CompoundTag();
                value.putString("block", entry.getKey().toString());
                value.putString("role", assignedRole.name());
                roleList.add(value);
            }
        }
        tag.put("block_roles", roleList);

        ListTag laneList = new ListTag();
        for (LaneDefinition lane : lanes) laneList.add(lane.toNbt());
        tag.put("lanes", laneList);

        ListTag pathTag = new ListTag();
        for (BlockPos pos : path) {
            CompoundTag point = new CompoundTag();
            point.putInt("x", pos.getX());
            point.putInt("y", pos.getY());
            point.putInt("z", pos.getZ());
            pathTag.add(point);
        }
        tag.put("path", pathTag);

        ListTag geometryTag = new ListTag();
        for (RoadPoint point : geometryPath) {
            CompoundTag value = new CompoundTag();
            value.putDouble("x", point.x());
            value.putDouble("y", point.y());
            value.putDouble("z", point.z());
            geometryTag.add(value);
        }
        tag.put("geometry_path", geometryTag);
        return tag;
    }

    public static RoadSegment fromNbt(CompoundTag tag) {
        ResourceLocation roadType = ResourceLocation.tryParse(tag.getString("road_type"));
        List<BlockPos> path = new ArrayList<>();
        ListTag pathTag = tag.getList("path", Tag.TAG_COMPOUND);
        for (int i = 0; i < pathTag.size(); i++) {
            CompoundTag point = pathTag.getCompound(i);
            path.add(new BlockPos(point.getInt("x"), point.getInt("y"), point.getInt("z")));
        }
        List<RoadPoint> geometryPath = new ArrayList<>();
        ListTag geometryTag = tag.getList("geometry_path", Tag.TAG_COMPOUND);
        for (int i = 0; i < geometryTag.size(); i++) {
            CompoundTag point = geometryTag.getCompound(i);
            geometryPath.add(new RoadPoint(point.getDouble("x"), point.getDouble("y"), point.getDouble("z")));
        }
        int width = Math.max(1, tag.getInt("width"));
        RoadProfile profile = RoadProfile.fromNbt(tag.getCompound("profile"), width);
        Map<ResourceLocation, Set<RoadBlockRole>> roles = new LinkedHashMap<>();
        ListTag roleList = tag.getList("block_roles", Tag.TAG_COMPOUND);
        for (int i = 0; i < roleList.size(); i++) {
            CompoundTag role = roleList.getCompound(i);
            ResourceLocation block = ResourceLocation.tryParse(role.getString("block"));
            if (block != null) roles.computeIfAbsent(block, ignored -> EnumSet.noneOf(RoadBlockRole.class))
                    .add(RoadBlockRole.fromName(role.getString("role")));
        }
        List<Integer> roadMarkingTracks = new ArrayList<>();
        ListTag markingTrackList = tag.getList("road_marking_tracks", Tag.TAG_INT);
        for (int i = 0; i < markingTrackList.size(); i++) roadMarkingTracks.add(markingTrackList.getInt(i));

        List<LaneDefinition> lanes = new ArrayList<>();
        ListTag laneList = tag.getList("lanes", Tag.TAG_COMPOUND);
        for (int i = 0; i < laneList.size(); i++) lanes.add(LaneDefinition.fromNbt(laneList.getCompound(i)));
        if (lanes.isEmpty()) lanes = LaneDefinition.defaults(profile);

        int surfaceY = tag.getInt("surface_y_offset");
        return new RoadSegment(
                tag.hasUUID("id") ? tag.getUUID("id") : UUID.randomUUID(),
                tag.getString("template"),
                roadType == null ? RoadTemplateSummary.DEFAULT_ROAD_TYPE : roadType,
                "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z,
                width,
                tag.getDouble("length"),
                BlockPos.of(tag.getLong("start")),
                BlockPos.of(tag.getLong("end")),
                path,
                profile,
                surfaceY,
                tag.contains("max_block_y_offset") ? tag.getInt("max_block_y_offset") : surfaceY + 2,
                geometryPath,
                tag.getBoolean("exact_sweep_geometry"),
                roles,
                lanes,
                tag.contains("sidewalk_y_offset") ? tag.getInt("sidewalk_y_offset") : surfaceY,
                tag.contains("curb_y_offset") ? tag.getInt("curb_y_offset") : surfaceY,
                tag.contains("marking_y_offset") ? tag.getInt("marking_y_offset") : surfaceY,
                tag.contains("bicycle_lane_y_offset") ? tag.getInt("bicycle_lane_y_offset") : surfaceY,
                roadMarkingTracks
        );
    }
}
