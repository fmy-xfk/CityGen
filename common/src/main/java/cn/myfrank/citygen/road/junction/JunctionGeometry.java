package cn.myfrank.citygen.road.junction;

import cn.myfrank.citygen.road.RoadSegment;

/**
 * P2 的连续几何结果：两个有限宽度道路中心线走廊的交集。
 * 该对象保持 double 精度，不依赖 BlockPos，也不绑定具体路口材料。
 * P3 的 JunctionRasterizer 再把这份隐式走廊交集栅格化。
 */
public record JunctionGeometry(RoadSegment roadA, RoadSegment roadB) { }
