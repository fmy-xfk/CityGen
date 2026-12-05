package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 一条已建成道路。整数 path 用于旧逻辑；geometryPath 保存路口计算用的高精度折线。
 * exactSweepGeometry 表示该折线是否为 RoadBuilder 实际使用的自适应扫掠采样序列。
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
        boolean exactSweepGeometry
) {
    public RoadSegment {
        path = path == null ? List.of() : List.copyOf(path);
        profile = profile == null ? RoadProfile.defaults(width) : profile;
        geometryPath = geometryPath == null || geometryPath.isEmpty()
                ? path.stream().map(pos -> new RoadPoint(pos.getX(), pos.getY(), pos.getZ())).toList()
                : List.copyOf(geometryPath);
    }

    /** 兼容上一版包含高精度几何路径的存档结构和调用。 */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, int maxBlockYOffset,
                       List<RoadPoint> geometryPath) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, maxBlockYOffset, geometryPath, false);
    }

    /** 兼容早期调用：当时的几何路径并非道路铺设器实际使用的自适应采样。 */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset, List<RoadPoint> geometryPath) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, surfaceYOffset, geometryPath, false);
    }

    /** 兼容前一版存档结构和调用。 */
    public RoadSegment(UUID id, String templateName, ResourceLocation roadType, Direction.Axis axis,
                       int width, double length, BlockPos start, BlockPos end, List<BlockPos> path,
                       RoadProfile profile, int surfaceYOffset) {
        this(id, templateName, roadType, axis, width, length, start, end, path,
                profile, surfaceYOffset, surfaceYOffset, null, false);
    }

    /** 兼容最初版本的存档结构和调用。 */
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
                RoadProfile.fromNbt(tag.getCompound("profile"), width),
                tag.getInt("surface_y_offset"),
                // Older road-network saves did not store the template's vertical extent.
                // Clear two blocks above the surface for those legacy segments so elevated
                // markings from pre-upgrade templates cannot remain inside the junction.
                tag.contains("max_block_y_offset")
                        ? tag.getInt("max_block_y_offset") : tag.getInt("surface_y_offset") + 2,
                geometryPath,
                tag.getBoolean("exact_sweep_geometry")
        );
    }
}
