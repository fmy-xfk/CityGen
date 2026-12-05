package cn.myfrank.citygen.road;

import net.minecraft.nbt.CompoundTag;

/**
 * 道路横截面配置。宽度从左到右分别划分为：人行道、非机动车道、机动车道、
 * 非机动车道、人行道。标线宽度是叠加在道路表面上的绘制属性，不占用道路横向宽度。
 */
public record RoadProfile(
        int carriagewayWidth,
        int bicycleLaneLeftWidth,
        int bicycleLaneRightWidth,
        int sidewalkLeftWidth,
        int sidewalkRightWidth,
        int laneCount,
        double laneWidth,
        int markingWidth
) {
    public RoadProfile {
        carriagewayWidth = Math.max(1, carriagewayWidth);
        bicycleLaneLeftWidth = Math.max(0, bicycleLaneLeftWidth);
        bicycleLaneRightWidth = Math.max(0, bicycleLaneRightWidth);
        sidewalkLeftWidth = Math.max(0, sidewalkLeftWidth);
        sidewalkRightWidth = Math.max(0, sidewalkRightWidth);
        laneCount = Math.max(1, laneCount);
        laneWidth = Double.isFinite(laneWidth) ? Math.max(1.0, laneWidth) : 3.0;
        markingWidth = Math.max(1, Math.min(4, markingWidth));
    }

    /** Compatibility constructor for P1-P6 profile data. */
    public RoadProfile(int carriagewayWidth, int sidewalkLeftWidth, int sidewalkRightWidth,
                       int laneCount, double laneWidth) {
        this(carriagewayWidth, 0, 0, sidewalkLeftWidth, sidewalkRightWidth,
                laneCount, laneWidth, 1);
    }

    public static RoadProfile defaults(int templateWidth) {
        return new RoadProfile(Math.max(1, templateWidth), 0, 0, 0, 0, 2, 3.0, 1);
    }

    /** Sum of configured band widths for display/debug only; it is not constrained to template width. */
    public int totalWidth() {
        return carriagewayWidth + bicycleLaneLeftWidth + bicycleLaneRightWidth
                + sidewalkLeftWidth + sidewalkRightWidth;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("carriageway_width", carriagewayWidth);
        tag.putInt("bicycle_lane_left_width", bicycleLaneLeftWidth);
        tag.putInt("bicycle_lane_right_width", bicycleLaneRightWidth);
        tag.putInt("sidewalk_left_width", sidewalkLeftWidth);
        tag.putInt("sidewalk_right_width", sidewalkRightWidth);
        tag.putInt("lane_count", laneCount);
        tag.putDouble("lane_width", laneWidth);
        tag.putInt("marking_width", markingWidth);
        return tag;
    }

    public static RoadProfile fromNbt(CompoundTag tag, int fallbackWidth) {
        if (tag == null || tag.isEmpty()) return defaults(fallbackWidth);
        // Old P1-P6 templates only contain carriageway + left/right sidewalk widths.
        return new RoadProfile(
                tag.contains("carriageway_width") ? tag.getInt("carriageway_width") : fallbackWidth,
                tag.getInt("bicycle_lane_left_width"),
                tag.getInt("bicycle_lane_right_width"),
                tag.getInt("sidewalk_left_width"),
                tag.getInt("sidewalk_right_width"),
                tag.contains("lane_count") ? tag.getInt("lane_count") : 2,
                tag.contains("lane_width") ? tag.getDouble("lane_width") : 3.0,
                tag.contains("marking_width") ? tag.getInt("marking_width") : 1
        );
    }
}
