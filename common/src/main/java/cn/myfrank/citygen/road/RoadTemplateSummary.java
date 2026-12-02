package cn.myfrank.citygen.road;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * 道路模板的“元数据”，可以在客户端与服务端之间传输，不包含模板方块数据。
 *
 * @param name     模板名（文件名）
 * @param axis     模板自身延伸方向（道路在模板里沿 X 还是 Z 方向铺开）
 * @param roadType 道路类型，例如 {@code citygen:double_concrete}
 * @param length   沿 {@link #axis} 方向的长度（方块数）
 * @param width    横截面宽度（方块数）
 * @param height   模板高度
 */
public record RoadTemplateSummary(
        String name,
        Direction.Axis axis,
        ResourceLocation roadType,
        int length,
        int width,
        int height
) {
    public static final ResourceLocation DEFAULT_ROAD_TYPE = new ResourceLocation("citygen", "double_concrete");

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("name", name);
        tag.putString("axis", axis == Direction.Axis.X ? "x" : "z");
        tag.putString("road_type", roadType.toString());
        tag.putInt("length", length);
        tag.putInt("width", width);
        tag.putInt("height", height);
        return tag;
    }

    public static RoadTemplateSummary fromNbt(CompoundTag tag) {
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("road_type"));
        return new RoadTemplateSummary(
                tag.getString("name"),
                "x".equals(tag.getString("axis")) ? Direction.Axis.X : Direction.Axis.Z,
                type == null ? DEFAULT_ROAD_TYPE : type,
                Math.max(1, tag.getInt("length")),
                Math.max(1, tag.getInt("width")),
                Math.max(1, tag.getInt("height"))
        );
    }

    public static ListTag listToNbt(List<RoadTemplateSummary> summaries) {
        ListTag list = new ListTag();
        for (RoadTemplateSummary summary : summaries) {
            list.add(summary.toNbt());
        }
        return list;
    }

    public static List<RoadTemplateSummary> listFromNbt(CompoundTag parent, String key) {
        List<RoadTemplateSummary> result = new ArrayList<>();
        ListTag list = parent.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            result.add(fromNbt(list.getCompound(i)));
        }
        return result;
    }
}
