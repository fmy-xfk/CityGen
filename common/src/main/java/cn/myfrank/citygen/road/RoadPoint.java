package cn.myfrank.citygen.road;

/**
 * 路网保存用的高精度中心线采样点（世界 X/Y/Z 坐标）。
 * X/Z 使用 Minecraft 方块中心坐标约定：方块 (x,z) 的中心为 (x+0.5,z+0.5)。
 */
public record RoadPoint(double x, double y, double z) { }
