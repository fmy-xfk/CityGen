package cn.myfrank.citygen.road;

import net.minecraft.nbt.CompoundTag;

/** 车道定义。laneIndex 从道路左侧向右侧递增；转向权限供后续标线阶段使用。 */
public record LaneDefinition(
        int laneIndex,
        double width,
        boolean allowLeftTurn,
        boolean allowStraight,
        boolean allowRightTurn
) {
    public LaneDefinition {
        laneIndex = Math.max(0, laneIndex);
        width = Double.isFinite(width) ? Math.max(1.0, width) : 3.0;
    }

    public static java.util.List<LaneDefinition> defaults(RoadProfile profile) {
        java.util.List<LaneDefinition> result = new java.util.ArrayList<>();
        for (int i = 0; i < profile.laneCount(); i++) {
            result.add(new LaneDefinition(i, profile.laneWidth(), true, true, true));
        }
        return java.util.List.copyOf(result);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("index", laneIndex);
        tag.putDouble("width", width);
        tag.putBoolean("left", allowLeftTurn);
        tag.putBoolean("straight", allowStraight);
        tag.putBoolean("right", allowRightTurn);
        return tag;
    }

    public static LaneDefinition fromNbt(CompoundTag tag) {
        return new LaneDefinition(tag.getInt("index"), tag.getDouble("width"),
                !tag.contains("left") || tag.getBoolean("left"),
                !tag.contains("straight") || tag.getBoolean("straight"),
                !tag.contains("right") || tag.getBoolean("right"));
    }
}
