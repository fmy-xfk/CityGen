package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import cn.myfrank.citygen.road.junction.JunctionBuilder;
import cn.myfrank.citygen.road.junction.JunctionDetector;
import cn.myfrank.citygen.road.junction.JunctionPlan;
import cn.myfrank.citygen.road.junction.JunctionGeometry;
import cn.myfrank.citygen.road.junction.JunctionRasterizer;
import cn.myfrank.citygen.road.RoadBlockRole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 沿中心线铺设道路模板。
 *
 * <p>模板按前进方向拆成横截面，再将每条横向轨迹沿曲线扫掠。采样间距根据曲率和道路宽度
 * 自适应缩小；相邻采样之间使用三维 supercover 网格遍历，补齐斜向穿过方块边/角时遗漏的
 * 格子。因此转弯处不再依赖“每隔一格放一个截面”这种容易留下楔形空洞的离散近似。</p>
 *
 * <p>曲线位置是方块中心的世界坐标，而 Minecraft 的 BlockPos 表示方块所在网格单元，
 * 所以世界坐标必须使用 floor 转换，不能使用 round（例如 118.5 应属于 x=118 的方块）。</p>
 *
 * <p>方块状态仍按最接近的 90° 旋转处理，因为原版 {@link Rotation} 不支持任意角度旋转。</p>
 */
public final class RoadBuilder {
    private static final double COORD_EPSILON = 1.0E-7;
    private static final double MAX_SAMPLE_STEP = 0.25;
    private static final double MIN_SAMPLE_STEP = 1.0 / 64.0;
    private static final double MAX_TRACK_MOVE = 0.35;
    private static final double TIE_EPSILON = 1.0E-10;

    private RoadBuilder() {
    }

    public record Result(RoadSegment segment, int sections, int blocks, int junctions, int junctionBlocks) {
    }

    private record TrackKey(int side, int localY) {
    }

    private record SectionResult(Map<TrackKey, Vec3> tracks, int blocks) {
    }

    public static Result build(
            ServerLevel level,
            RoadTemplate template,
            BlockPos start,
            float startAngle,
            BlockPos end,
            float endAngle
    ) {
        CurveData curve = RoadMath.createCurve(start, startAngle, end, endAngle);
        double totalLength = Math.max(1.0, curve.getLength());
        int templateLength = Math.max(1, template.length());
        boolean alongX = template.axis() == Direction.Axis.X;

        Map<Integer, List<RoadTemplate.LocalBlock>> sections = new HashMap<>();
        List<RoadTemplate.LocalBlock> templateBlocks = template.blocks();
        List<Integer> roadMarkingTracks = templateBlocks.stream()
                .filter(block -> block.hasRole(RoadBlockRole.ROAD_MARKING))
                .map(block -> alongX ? block.z() : block.x())
                .distinct().sorted().toList();
        for (RoadTemplate.LocalBlock block : templateBlocks) {
            int forward = alongX ? block.x() : block.z();
            sections.computeIfAbsent(forward, key -> new ArrayList<>()).add(block);
        }
        if (sections.isEmpty()) {
            throw new IllegalStateException("Road template '" + template.name() + "' is empty");
        }

        int sectionsPlaced = 0;
        int placed = 0;
        int previousLogicalSection = Integer.MIN_VALUE;
        Map<TrackKey, Vec3> previousTracks = Map.of();
        // Persist the exact adaptive samples consumed by the sweep placer. Re-sampling
        // the same curve later at a fixed 0.25 spacing can differ at voxel boundaries,
        // leaving one-block fragments when the junction mask is reconstructed.
        List<RoadPoint> placedGeometryPath = new ArrayList<>();

        // 每个模板纵向单元以其中心 s=i 对齐到中心线。额外向两端延伸半格，
        // 让起点/终点所在方块也获得完整覆盖。
        double s = -0.5 + MIN_SAMPLE_STEP;
        double endS = totalLength + 0.5 - MIN_SAMPLE_STEP;
        while (s <= endS + COORD_EPSILON) {
            double curveS = clamp(s, 0.0, totalLength);
            int logicalSection = Math.max(0, (int) Math.floor(curveS + 0.5 + COORD_EPSILON));
            int sectionIndex = logicalSection % templateLength;
            List<RoadTemplate.LocalBlock> section = sections.get(sectionIndex);

            if (logicalSection != previousLogicalSection) {
                sectionsPlaced++;
                previousLogicalSection = logicalSection;
            }

            Vec3 center = extendedPosition(curve, s, totalLength);
            Vec3 tangent = RoadMath.tangent(curve, curveS);
            boolean newGeometryPoint = placedGeometryPath.isEmpty();
            if (!newGeometryPoint) {
                RoadPoint last = placedGeometryPath.get(placedGeometryPath.size() - 1);
                double dx = center.x - last.x();
                double dy = center.y - last.y();
                double dz = center.z - last.z();
                newGeometryPoint = dx * dx + dy * dy + dz * dz > 1.0E-12;
            }
            if (newGeometryPoint) {
                placedGeometryPath.add(new RoadPoint(center.x, center.y, center.z));
            }

            if (section == null || section.isEmpty()) {
                // 模板该截面本来就是空的，不跨越它连接前后截面。
                previousTracks = Map.of();
            } else {
                SectionResult result = placeSweptSection(
                        level, template, section, center, tangent, previousTracks, alongX);
                placed += result.blocks();
                previousTracks = result.tracks();
            }

            double step = adaptiveSampleStep(curve, curveS, totalLength, template.width() / 2.0);
            s += step;
        }

        List<BlockPos> path = RoadMath.samplePath(curve);
        RoadSegment segment = new RoadSegment(
                UUID.randomUUID(),
                template.name(),
                template.roadType(),
                template.axis(),
                template.width(),
                totalLength,
                start,
                end,
                path,
                template.profile(),
                template.surfaceYOffset(),
                template.maxBlockYOffset(),
                placedGeometryPath,
                true,
                template.blockRoles(),
                template.lanes(),
                template.yOffsetForRole(RoadBlockRole.SIDEWALK),
                template.yOffsetForRole(RoadBlockRole.CURB),
                template.yOffsetForRole(RoadBlockRole.ROAD_MARKING),
                template.yOffsetForRole(RoadBlockRole.BICYCLE_LANE),
                roadMarkingTracks);
        RoadNetworkData network = RoadNetworkData.get(level);
        List<RoadSegment> roadNetworkSnapshot = new ArrayList<>(network.roads());
        List<JunctionGeometry> junctionGeometry = JunctionDetector.detectNewRoad(roadNetworkSnapshot, segment);
        roadNetworkSnapshot.add(segment);
        // Include smooth continuation segments whose shared endpoint lies in this junction.
        // The detector suppresses those collinear seams as non-junctions, but their approaches
        // still need crosswalk generation and old-marking cleanup.
        List<JunctionPlan> junctionPlans = JunctionRasterizer.rasterize(junctionGeometry, roadNetworkSnapshot);
        network.addRoad(segment);
        int junctionBlocks = JunctionBuilder.build(level, junctionPlans, network.roads());
        return new Result(segment, sectionsPlaced, placed, junctionPlans.size(), junctionBlocks);
    }

    /** 放置一个采样截面，并把同一侧向/高度轨迹连接到上一个截面。 */
    private static SectionResult placeSweptSection(
            ServerLevel level,
            RoadTemplate template,
            List<RoadTemplate.LocalBlock> blocks,
            Vec3 center,
            Vec3 tangent,
            Map<TrackKey, Vec3> previousTracks,
            boolean alongX
    ) {
        Vec3 forward = new Vec3(tangent.x, 0.0, tangent.z);
        if (forward.lengthSqr() < 1.0E-8) {
            forward = new Vec3(0.0, 0.0, 1.0);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);

        // 模板沿 X 时，本地 +Z 是道路右侧；模板沿 Z 时，本地 +X 是道路左侧。
        // 这个符号差异必须显式处理，否则 Z 轴模板会被镜像到中心线另一侧。
        Vec3 sideBasis = alongX ? right : right.scale(-1.0);
        double baseY = Math.floor(center.y + COORD_EPSILON);

        Direction localForward = alongX ? Direction.EAST : Direction.SOUTH;
        Direction worldForward = horizontalDirection(forward);
        Rotation rotation = rotationFor(localForward, worldForward);
        double halfSide = (template.width() - 1) / 2.0;
        Map<TrackKey, Vec3> currentTracks = new HashMap<>(blocks.size());
        int placed = 0;

        for (RoadTemplate.LocalBlock block : blocks) {
            int side = alongX ? block.z() : block.x();
            double sideOffset = side - halfSide;
            Vec3 trackPoint = new Vec3(
                    center.x + sideBasis.x * sideOffset,
                    baseY + block.y() + 0.5,
                    center.z + sideBasis.z * sideOffset);
            TrackKey key = new TrackKey(side, block.y());
            BlockState state = block.state().rotate(rotation);

            Vec3 previousPoint = previousTracks.get(key);
            if (previousPoint == null) {
                placed += placeBlock(level, blockPos(trackPoint), state);
            } else {
                placed += placeSupercoverSegment(level, previousPoint, trackPoint, state);
            }
            currentTracks.put(key, trackPoint);
        }

        return new SectionResult(currentTracks, placed);
    }

    /**
     * 自适应采样：控制道路外缘的实际位移，而不只是控制中心线的采样距离。
     * 曲率越大、道路越宽，采样间距就越小。
     */
    private static double adaptiveSampleStep(CurveData curve, double s, double length, double halfWidth) {
        double probeS = Math.min(length, s + MAX_SAMPLE_STEP);
        double deltaS = probeS - s;
        if (deltaS <= 1.0E-5) {
            return MAX_SAMPLE_STEP;
        }

        Vec3 tangent0 = RoadMath.tangent(curve, s);
        Vec3 tangent1 = RoadMath.tangent(curve, probeS);
        double dot = clamp(tangent0.x * tangent1.x + tangent0.z * tangent1.z, -1.0, 1.0);
        double curvature = Math.acos(dot) / deltaS;
        double centerSpeed = curve.getPosition(probeS).subtract(curve.getPosition(s)).length() / deltaS;
        double outerTrackSpeed = centerSpeed + halfWidth * curvature;
        return clamp(MAX_TRACK_MOVE / Math.max(1.0, outerTrackSpeed),
                MIN_SAMPLE_STEP, MAX_SAMPLE_STEP);
    }

    /** 在曲线端点外沿端点切线延伸半格。 */
    private static Vec3 extendedPosition(CurveData curve, double s, double length) {
        if (s < 0.0) {
            Vec3 start = curve.getPosition(0.0);
            return start.add(RoadMath.tangent(curve, 0.0).scale(s));
        }
        if (s > length) {
            Vec3 end = curve.getPosition(length);
            return end.add(RoadMath.tangent(curve, length).scale(s - length));
        }
        return curve.getPosition(s);
    }

    /**
     * 对两次采样间的连续轨迹执行 3D supercover 遍历。
     * 若线段恰好穿过网格棱/顶点，会把所有接触到的相邻体素一并覆盖，避免对角线漏格。
     */
    private static int placeSupercoverSegment(
            ServerLevel level,
            Vec3 from,
            Vec3 to,
            BlockState state
    ) {
        int x = floorBlock(from.x);
        int y = floorBlock(from.y);
        int z = floorBlock(from.z);
        int endX = floorBlock(to.x);
        int endY = floorBlock(to.y);
        int endZ = floorBlock(to.z);

        int placed = placeBlock(level, new BlockPos(x, y, z), state);
        if (x == endX && y == endY && z == endZ) {
            return placed;
        }

        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        int stepX = Double.compare(dx, 0.0);
        int stepY = Double.compare(dy, 0.0);
        int stepZ = Double.compare(dz, 0.0);
        double tDeltaX = dx == 0.0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double tDeltaY = dy == 0.0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dy);
        double tDeltaZ = dz == 0.0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        double tMaxX = firstBoundaryT(from.x, x, stepX, dx);
        double tMaxY = firstBoundaryT(from.y, y, stepY, dy);
        double tMaxZ = firstBoundaryT(from.z, z, stepZ, dz);

        // 每次前进到最近的网格边界。多轴同时相交时，枚举所有非空轴组合，
        // 这正是 supercover 与普通 3D DDA 的区别。
        while (x != endX || y != endY || z != endZ) {
            double nextT = Math.min(tMaxX, Math.min(tMaxY, tMaxZ));
            boolean crossX = Math.abs(tMaxX - nextT) <= TIE_EPSILON;
            boolean crossY = Math.abs(tMaxY - nextT) <= TIE_EPSILON;
            boolean crossZ = Math.abs(tMaxZ - nextT) <= TIE_EPSILON;
            int crossedAxes = (crossX ? 1 : 0) | (crossY ? 2 : 0) | (crossZ ? 4 : 0);

            for (int mask = 1; mask < 8; mask++) {
                if ((mask & crossedAxes) != mask) {
                    continue;
                }
                int candidateX = x + ((mask & 1) != 0 ? stepX : 0);
                int candidateY = y + ((mask & 2) != 0 ? stepY : 0);
                int candidateZ = z + ((mask & 4) != 0 ? stepZ : 0);
                placed += placeBlock(level, new BlockPos(candidateX, candidateY, candidateZ), state);
            }

            if (crossX) {
                x += stepX;
                tMaxX += tDeltaX;
            }
            if (crossY) {
                y += stepY;
                tMaxY += tDeltaY;
            }
            if (crossZ) {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
        }
        return placed;
    }

    private static double firstBoundaryT(double coordinate, int cell, int step, double delta) {
        if (step == 0) {
            return Double.POSITIVE_INFINITY;
        }
        double boundary = step > 0 ? cell + 1.0 : cell;
        return (boundary - coordinate) / delta;
    }

    private static int placeBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (!level.isInWorldBounds(pos) || level.getBlockState(pos).equals(state)) {
            return 0;
        }
        return level.setBlock(pos, state, Block.UPDATE_ALL) ? 1 : 0;
    }

    private static BlockPos blockPos(Vec3 worldPosition) {
        return new BlockPos(
                floorBlock(worldPosition.x),
                floorBlock(worldPosition.y),
                floorBlock(worldPosition.z));
    }

    private static int floorBlock(double coordinate) {
        return (int) Math.floor(coordinate);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Direction horizontalDirection(Vec3 forward) {
        if (Math.abs(forward.x) >= Math.abs(forward.z)) {
            return forward.x >= 0 ? Direction.EAST : Direction.WEST;
        }
        return forward.z >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** 找到把 {@code localForward} 旋到 {@code worldForward} 的 90° 旋转。 */
    private static Rotation rotationFor(Direction localForward, Direction worldForward) {
        for (Rotation rotation : Rotation.values()) {
            if (rotation.rotate(localForward) == worldForward) {
                return rotation;
            }
        }
        return Rotation.NONE;
    }
}
