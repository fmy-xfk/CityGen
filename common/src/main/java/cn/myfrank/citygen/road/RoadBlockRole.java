package cn.myfrank.citygen.road;

/** 供道路与路口生成器理解的模板方块语义。 */
public enum RoadBlockRole {
    ROAD_SURFACE,
    BICYCLE_LANE,
    SIDEWALK,
    ROAD_MARKING,
    CURB,
    DECORATION,
    OTHER;

    public static RoadBlockRole fromName(String name) {
        if (name == null || name.isBlank()) return OTHER;
        try {
            return valueOf(name.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return OTHER;
        }
    }
}
