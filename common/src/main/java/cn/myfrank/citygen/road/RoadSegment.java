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
 * 一条已经建成的道路，是存档数据库中供路口计算使用的最小单位。
 *
 * @param id           唯一 id
 * @param templateName 使用的道路模板名
 * @param roadType     道路类型
 * @param axis         模板延伸方向
 * @param width        道路宽度（横截面方块数）
 * @param length       中心线长度
 * @param start        起点方块
 * @param end          终点方块
 * @param path         以 1 格间隔采样的三维中心线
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
        List<BlockPos> path
) {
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

        ListTag pathTag = new ListTag();
        for (BlockPos pos : path) {
            CompoundTag point = new CompoundTag();
            point.putInt("x", pos.getX());
            point.putInt("y", pos.getY());
            point.putInt("z", pos.getZ());
            pathTag.add(point);
        }
        tag.put("path", pathTag);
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
        return new RoadSegment(
                tag.hasUUID("id") ? tag.getUUID("id") : UUID.randomUUID(),
                tag.getString("template"),
                roadType == null ? RoadTemplateSummary.DEFAULT_ROAD_TYPE : roadType,
                "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z,
                Math.max(1, tag.getInt("width")),
                tag.getDouble("length"),
                BlockPos.of(tag.getLong("start")),
                BlockPos.of(tag.getLong("end")),
                path
        );
    }
}
