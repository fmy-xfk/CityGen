package cn.myfrank.citygen.road.junction;

import cn.myfrank.citygen.road.RoadPoint;
import cn.myfrank.citygen.road.RoadSegment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * P3：将 P2 的连续道路走廊交集栅格化为 Minecraft 方块网格。
 *
 * <p>使用 RoadSegment 持久化的高精度几何折线，而不是整数 BlockPos 中心线。每条道路由
 * 一串有限宽度的扫掠走廊表示；对每对参与道路，按线段空间索引求走廊交集，再把交集转换
 * 为方块坐标。浅角度也不会先被整数中心线量化成长距离的水平/竖直台阶。</p>
 */
public final class JunctionRasterizer {
    private static final double EPS = 1.0E-7;
    private static final double SAME_LEVEL_TOLERANCE = 0.5;
    private static final double MAX_PAIR_CANDIDATE_AREA = 250_000.0;
    // Maximum support radius of a unit Minecraft block in an arbitrary horizontal direction.
    // The exact per-segment support is calculated from the segment normal below.
    private static final double MAX_BLOCK_SUPPORT = Math.sqrt(0.5);
    private static final int SPATIAL_BUCKET_SIZE = 16;

    private JunctionRasterizer() { }

    /** 将连续几何交集转换为方块网格，并合并同一连通路口的多个道路对。 */
    public static List<JunctionPlan> rasterize(List<JunctionGeometry> geometries) {
        return rasterize(geometries, List.of());
    }

    /**
     * Rasterizes new intersections and also attaches same-road continuation segments from the
     * road network. This matters when a straight road was built in two operations and the build
     * seam lies exactly inside another road's junction: the seam itself is not a junction, but
     * the other half must still contribute its approach/crosswalk and old-marking cleanup.
     */
    public static List<JunctionPlan> rasterize(List<JunctionGeometry> geometries,
                                                List<RoadSegment> networkRoads) {
        if (geometries == null || geometries.isEmpty()) return List.of();
        Map<BlockPos, Set<UUID>> cellRoadIds = new HashMap<>();
        for (JunctionGeometry geometry : geometries) {
            if (geometry == null) continue;
            RoadSegment a = geometry.roadA();
            RoadSegment b = geometry.roadB();
            Set<BlockPos> cells = rasterizePair(a, b);
            for (BlockPos cell : cells) {
                Set<UUID> ids = cellRoadIds.computeIfAbsent(cell, ignored -> new LinkedHashSet<>());
                ids.add(a.id());
                ids.add(b.id());
            }
        }
        List<JunctionPlan> components = connectedComponents(cellRoadIds);
        Map<UUID, RoadSegment> byId = new HashMap<>();
        if (networkRoads != null) {
            for (RoadSegment road : networkRoads) if (road != null) byId.put(road.id(), road);
        }
        for (JunctionGeometry geometry : geometries) {
            if (geometry == null) continue;
            byId.put(geometry.roadA().id(), geometry.roadA());
            byId.put(geometry.roadB().id(), geometry.roadB());
        }
        List<JunctionPlan> withApproaches = new ArrayList<>(components.size());
        for (JunctionPlan component : components) {
            Set<UUID> roadIds = expandContinuationRoads(component.roadIds(), byId, component.cells());
            withApproaches.add(new JunctionPlan(roadIds, component.cells(),
                    findApproaches(roadIds, byId, component.cells())));
        }
        return List.copyOf(withApproaches);
    }

    /**
     * Add same-road pieces that continue a participant through this junction component. The
     * detector intentionally filters a smooth endpoint seam, so without this expansion a plan
     * created by a second build operation would only know about one half of the street.
     */
    private static Set<UUID> expandContinuationRoads(Set<UUID> initialIds,
                                                       Map<UUID, RoadSegment> byId,
                                                       List<BlockPos> componentCells) {
        Set<UUID> expanded = new LinkedHashSet<>(initialIds);
        if (expanded.isEmpty() || byId.isEmpty() || componentCells.isEmpty()) return expanded;
        List<RoadSegment> ordered = byId.values().stream()
                .sorted(java.util.Comparator.comparing(road -> road.id().toString())).toList();
        boolean changed;
        do {
            changed = false;
            List<UUID> currentIds = List.copyOf(expanded);
            for (RoadSegment candidate : ordered) {
                if (expanded.contains(candidate.id()) || !endpointNearComponent(candidate, componentCells)) continue;
                for (UUID currentId : currentIds) {
                    if (areSmoothContinuations(byId.get(currentId), candidate)) {
                        expanded.add(candidate.id());
                        changed = true;
                        break;
                    }
                }
            }
        } while (changed);
        return expanded;
    }

    private static boolean endpointNearComponent(RoadSegment road, List<BlockPos> cells) {
        if (road == null || cells == null || cells.isEmpty()) return false;
        Set<BlockPos> footprint = new HashSet<>(cells);
        double radius = Math.max(1.5, road.width() * 0.5 + 1.5);
        double radiusSquared = radius * radius;
        int search = (int) Math.ceil(radius);
        BlockPos[] endpoints = {road.start(), road.end()};
        for (BlockPos endpoint : endpoints) {
            if (endpoint == null) continue;
            double ey = endpoint.getY() + road.surfaceYOffset();
            for (int x = endpoint.getX() - search; x <= endpoint.getX() + search; x++) {
                for (int z = endpoint.getZ() - search; z <= endpoint.getZ() + search; z++) {
                    double dx = x - endpoint.getX();
                    double dz = z - endpoint.getZ();
                    if (dx * dx + dz * dz > radiusSquared + EPS) continue;
                    for (int y = (int) Math.floor(ey) - 1; y <= (int) Math.ceil(ey) + 1; y++) {
                        BlockPos cell = new BlockPos(x, y, z);
                        if (footprint.contains(cell) && Math.abs(y - ey) <= 1.5) return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean areSmoothContinuations(RoadSegment a, RoadSegment b) {
        if (a == null || b == null || a.id().equals(b.id())) return false;
        BlockPos[] aEnds = {a.start(), a.end()};
        BlockPos[] bEnds = {b.start(), b.end()};
        final double endpointPairToleranceSquared = 1.25 * 1.25;
        for (BlockPos pa : aEnds) {
            if (pa == null) continue;
            for (BlockPos pb : bEnds) {
                if (pb == null) continue;
                double dx = pa.getX() - pb.getX();
                double dz = pa.getZ() - pb.getZ();
                double dy = pa.getY() + a.surfaceYOffset() - pb.getY() - b.surfaceYOffset();
                if (dx * dx + dz * dz > endpointPairToleranceSquared + EPS
                        || Math.abs(dy) > SAME_LEVEL_TOLERANCE) continue;
                double[] da = inwardDirection(a, pa);
                double[] db = inwardDirection(b, pb);
                if (da == null || db == null) continue;
                double dot = da[0] * db[0] + da[1] * db[1];
                if (dot <= -0.9238795325) return true;
            }
        }
        return false;
    }


    /** Lateral position of a world point in the road template's local side axis. */
    public record RoadLateral(double lateral, double distanceSquared, double centerY, boolean onSegment) { }

    /**
     * Reusable spatially indexed tester for one road. A builder creates one per approach road,
     * avoiding an O(cells × every geometry sample) scan during voxel classification.
     */
    public static final class RoadBandTester {
        private final RoadSegment road;
        private final List<Line> roadLines;
        private final Map<Long, List<Integer>> index;
        private final double searchRadius;

        private RoadBandTester(RoadSegment road) {
            this.road = road;
            this.roadLines = lines(road);
            this.searchRadius = Math.max(1.0, road.width() / 2.0 + 1.0);
            this.index = buildSpatialIndex(roadLines, searchRadius);
        }

        public RoadLateral locate(double x, double z) {
            RoadLateral best = null;
            for (int candidate : candidates(x, z)) {
                Line line = roadLines.get(candidate);
                Projection projection = project(line, x, z);
                double dx = line.bx - line.ax;
                double dz = line.bz - line.az;
                double lengthSquared = dx * dx + dz * dz;
                boolean onSegment = lengthSquared < EPS
                        ? projection.distanceSquared <= 0.25 + EPS
                        : projection.t >= -EPS && projection.t <= 1.0 + EPS;
                if (onSegment && (best == null || projection.distanceSquared < best.distanceSquared())) {
                    best = new RoadLateral(projection.lateral, projection.distanceSquared, projection.y, true);
                }
            }
            return best;
        }

        public boolean blockIntersectsCarriageway(BlockPos block) {
            return blockIntersectsBand(block, carriagewayMin(road), carriagewayMax(road));
        }

        public boolean blockIntersectsBicycleLane(BlockPos block) {
            double negativeMin = bicycleLaneNegativeMin(road);
            double negativeMax = bicycleLaneNegativeMax(road);
            double positiveMin = bicycleLanePositiveMin(road);
            double positiveMax = bicycleLanePositiveMax(road);
            return (negativeMax - negativeMin > EPS
                        && blockIntersectsBand(block, negativeMin, negativeMax))
                    || (positiveMax - positiveMin > EPS
                        && blockIntersectsBand(block, positiveMin, positiveMax));
        }

        public boolean blockIntersectsSidewalk(BlockPos block) {
            double negativeMin = -road.width() / 2.0;
            double negativeMax = negativeMin + sidewalkWidthOnNegativeSide(road);
            double positiveMax = road.width() / 2.0;
            double positiveMin = positiveMax - sidewalkWidthOnPositiveSide(road);
            return (negativeMax - negativeMin > EPS
                        && blockIntersectsBand(block, negativeMin, negativeMax))
                    || (positiveMax - positiveMin > EPS
                        && blockIntersectsBand(block, positiveMin, positiveMax));
        }

        private boolean blockIntersectsBand(BlockPos block, double lateralMin, double lateralMax) {
            if (block == null || lateralMax - lateralMin < EPS) return false;
            double offset = (lateralMin + lateralMax) * 0.5;
            double halfWidth = (lateralMax - lateralMin) * 0.5;
            double x = block.getX() + 0.5;
            double z = block.getZ() + 0.5;
            for (int candidate : candidates(x, z)) {
                Line source = roadLines.get(candidate);
                double dx = source.bx - source.ax;
                double dz = source.bz - source.az;
                double length = Math.hypot(dx, dz);
                if (length < EPS) continue;
                double tx = dx / length;
                double tz = dz / length;
                double sideX = -tz * source.sideSign;
                double sideZ = tx * source.sideSign;
                Line shifted = new Line(source.ax + sideX * offset, source.az + sideZ * offset,
                        source.bx + sideX * offset, source.bz + sideZ * offset,
                        source.ay, source.by, source.sideSign, source.capStart, source.capEnd);
                Projection projection = project(shifted, x, z);
                if (Math.abs(block.getY() - (Math.floor(projection.y) + road.surfaceYOffset())) > 0.75) continue;
                if (blockIntersectsCorridor(projection, shifted, halfWidth)) return true;
            }
            return false;
        }

        private Set<Integer> candidates(double x, double z) {
            Set<Integer> result = new HashSet<>();
            int minX = bucket(x - searchRadius), maxX = bucket(x + searchRadius);
            int minZ = bucket(z - searchRadius), maxZ = bucket(z + searchRadius);
            for (int bx = minX; bx <= maxX; bx++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    List<Integer> found = index.get(bucketKey(bx, bz));
                    if (found != null) result.addAll(found);
                }
            }
            return result;
        }
    }

    public static RoadBandTester tester(RoadSegment road) {
        return road == null ? null : new RoadBandTester(road);
    }

    public static RoadLateral locate(RoadSegment road, double x, double z) {
        RoadBandTester tester = tester(road);
        return tester == null ? null : tester.locate(x, z);
    }

    private static int sidewalkWidthOnNegativeSide(RoadSegment road) {
        int width = Math.max(1, road.width());
        int requested = road.axis() == Direction.Axis.X
                ? road.profile().sidewalkLeftWidth() : road.profile().sidewalkRightWidth();
        return Math.max(0, Math.min(width, requested));
    }

    private static int sidewalkWidthOnPositiveSide(RoadSegment road) {
        int width = Math.max(1, road.width());
        int requested = road.axis() == Direction.Axis.X
                ? road.profile().sidewalkRightWidth() : road.profile().sidewalkLeftWidth();
        // Left sidewalk wins if the requested side widths exceed the available template width.
        return Math.max(0, Math.min(width - sidewalkWidthOnNegativeSide(road), requested));
    }

    private static double bicycleWidthOnNegativeSide(RoadSegment road) {
        int requested = road.axis() == Direction.Axis.X
                ? road.profile().bicycleLaneLeftWidth() : road.profile().bicycleLaneRightWidth();
        return Math.max(0.0, Math.min(roadwayMax(road) - roadwayMin(road), requested));
    }

    private static double bicycleWidthOnPositiveSide(RoadSegment road) {
        int requested = road.axis() == Direction.Axis.X
                ? road.profile().bicycleLaneRightWidth() : road.profile().bicycleLaneLeftWidth();
        double available = Math.max(0.0, roadwayMax(road) - roadwayMin(road)
                - bicycleWidthOnNegativeSide(road));
        return Math.max(0.0, Math.min(available, requested));
    }

    /** Entire template-width band except the two edge sidewalks. */
    public static double roadwayMin(RoadSegment road) {
        return -road.width() / 2.0 + sidewalkWidthOnNegativeSide(road);
    }

    public static double roadwayMax(RoadSegment road) {
        return road.width() / 2.0 - sidewalkWidthOnPositiveSide(road);
    }

    public static double bicycleLaneNegativeMin(RoadSegment road) {
        return roadwayMin(road);
    }

    public static double bicycleLaneNegativeMax(RoadSegment road) {
        return bicycleLaneNegativeMin(road) + bicycleWidthOnNegativeSide(road);
    }

    public static double bicycleLanePositiveMin(RoadSegment road) {
        return roadwayMax(road) - bicycleWidthOnPositiveSide(road);
    }

    public static double bicycleLanePositiveMax(RoadSegment road) {
        return roadwayMax(road);
    }

    /** Explicit motor carriageway is centered in the space left between the configured bike lanes. */
    public static double carriagewayMin(RoadSegment road) {
        double availableMin = bicycleLaneNegativeMax(road);
        double availableMax = bicycleLanePositiveMin(road);
        double available = Math.max(0.0, availableMax - availableMin);
        double requested = Math.max(0.0, road.profile().carriagewayWidth());
        double actual = Math.min(available, requested);
        double center = (availableMin + availableMax) * 0.5;
        return center - actual * 0.5;
    }

    public static double carriagewayMax(RoadSegment road) {
        double availableMin = bicycleLaneNegativeMax(road);
        double availableMax = bicycleLanePositiveMin(road);
        double available = Math.max(0.0, availableMax - availableMin);
        double actual = Math.min(available, Math.max(0.0, road.profile().carriagewayWidth()));
        double center = (availableMin + availableMax) * 0.5;
        return center + actual * 0.5;
    }

    public static boolean isCarriageway(RoadSegment road, RoadLateral hit) {
        if (road == null || hit == null) return false;
        return hit.lateral() >= carriagewayMin(road) - EPS
                && hit.lateral() <= carriagewayMax(road) + EPS
                && Math.abs(hit.lateral()) <= road.width() / 2.0 + EPS;
    }

    public static boolean isBicycleLane(RoadSegment road, RoadLateral hit) {
        if (road == null || hit == null) return false;
        double lateral = hit.lateral();
        return (bicycleLaneNegativeMax(road) - bicycleLaneNegativeMin(road) > EPS
                    && lateral >= bicycleLaneNegativeMin(road) - EPS
                    && lateral <= bicycleLaneNegativeMax(road) + EPS)
                || (bicycleLanePositiveMax(road) - bicycleLanePositiveMin(road) > EPS
                    && lateral >= bicycleLanePositiveMin(road) - EPS
                    && lateral <= bicycleLanePositiveMax(road) + EPS);
    }

    public static boolean isSidewalk(RoadSegment road, RoadLateral hit) {
        if (road == null || hit == null) return false;
        double lateral = hit.lateral();
        double negativeMin = -road.width() / 2.0;
        double negativeMax = negativeMin + sidewalkWidthOnNegativeSide(road);
        double positiveMax = road.width() / 2.0;
        double positiveMin = positiveMax - sidewalkWidthOnPositiveSide(road);
        return (sidewalkWidthOnNegativeSide(road) > 0
                    && lateral >= negativeMin - EPS && lateral <= negativeMax + EPS)
                || (sidewalkWidthOnPositiveSide(road) > 0
                    && lateral >= positiveMin - EPS && lateral <= positiveMax + EPS);
    }

    /** Voxel-footprint version of the semantic carriageway test; uses the same SAT sweep as P3. */
    public static boolean blockIntersectsCarriageway(RoadSegment road, BlockPos block) {
        RoadBandTester tester = tester(road);
        return tester != null && tester.blockIntersectsCarriageway(block);
    }

    /** Voxel-footprint version of the two independent bicycle-lane bands. */
    public static boolean blockIntersectsBicycleLane(RoadSegment road, BlockPos block) {
        RoadBandTester tester = tester(road);
        return tester != null && tester.blockIntersectsBicycleLane(block);
    }

    /** Voxel-footprint version of the two independent sidewalk bands. */
    public static boolean blockIntersectsSidewalk(RoadSegment road, BlockPos block) {
        RoadBandTester tester = tester(road);
        return tester != null && tester.blockIntersectsSidewalk(block);
    }

    private static List<JunctionApproach> findApproaches(Set<UUID> roadIds, Map<UUID, RoadSegment> roads,
                                                          List<BlockPos> componentCells) {
        List<JunctionApproach> result = new ArrayList<>();
        List<RoadSegment> participants = roadIds.stream().map(roads::get).filter(java.util.Objects::nonNull)
                .sorted(java.util.Comparator.comparing(RoadSegment::templateName)
                        .thenComparing(road -> road.id().toString())).toList();
        Map<UUID, RoadBandTester> testers = new HashMap<>();
        for (RoadSegment participant : participants) testers.put(participant.id(), tester(participant));

        // Restrict approach detection to this connected intersection component. A road may
        // cross another curved road more than once, so each contiguous run becomes its own
        // pair of approach boundaries.
        Set<Long> componentFootprint = new HashSet<>();
        for (BlockPos cell : componentCells) componentFootprint.add(xzKey(cell.getX(), cell.getZ()));

        Set<String> emitted = new HashSet<>();
        for (RoadSegment road : participants) {
            List<RoadPoint> points = road.geometryPath();
            if (points.size() < 2) continue;

            int count = points.size();
            double[] stations = new double[count];
            boolean[] inside = new boolean[count];
            for (int i = 1; i < count; i++) {
                RoadPoint previous = points.get(i - 1);
                RoadPoint current = points.get(i);
                stations[i] = stations[i - 1]
                        + Math.hypot(current.x() - previous.x(), current.z() - previous.z());
            }

            for (int i = 0; i < count; i++) {
                RoadPoint point = points.get(i);
                RoadPoint before = points.get(Math.max(0, i - 1));
                RoadPoint after = points.get(Math.min(count - 1, i + 1));
                double tangentX = after.x() - before.x();
                double tangentZ = after.z() - before.z();
                double tangentLength = Math.hypot(tangentX, tangentZ);
                if (tangentLength < EPS) continue;
                tangentX /= tangentLength;
                tangentZ /= tangentLength;
                inside[i] = crossSectionIntersectsComponent(road, point, tangentX, tangentZ,
                        participants, testers, componentFootprint);
            }

            // Extract contiguous overlap intervals. Using a one-block minimum interval used
            // to discard endpoint-built approaches whose overlap happened to be shorter than
            // one block (common when a road was constructed as two consecutive segments).
            int i = 0;
            while (i < count) {
                while (i < count && !inside[i]) i++;
                if (i >= count) break;
                int runStart = i;
                while (i + 1 < count && inside[i + 1]) i++;
                int runEnd = i;

                double entryStation = runStart == 0 ? 0.0
                        : (stations[runStart - 1] + stations[runStart]) * 0.5;
                double exitStation = runEnd == count - 1 ? stations[count - 1]
                        : (stations[runEnd] + stations[runEnd + 1]) * 0.5;
                double totalLength = stations[count - 1];

                // A branch terminating inside a crossing road has no approach beyond its
                // terminal endpoint. Emit only sides with real road geometry outside this run.
                if (entryStation >= 0.75) {
                    addApproachOnce(result, emitted, new JunctionApproach(road.id(), entryStation, true));
                }
                if (totalLength - exitStation >= 0.75) {
                    addApproachOnce(result, emitted, new JunctionApproach(road.id(), exitStation, false));
                }
                i++;
            }
        }
        return List.copyOf(result);
    }

    /**
     * Detect overlap across the complete non-sidewalk cross-section, not only its centre.
     * This matters for asymmetric bicycle lanes and for road segments which end exactly at
     * the intersection seam: the useful overlap can be on one side of the carriageway.
     */
    private static boolean crossSectionIntersectsComponent(
            RoadSegment road, RoadPoint point, double tangentX, double tangentZ,
            List<RoadSegment> participants, Map<UUID, RoadBandTester> testers,
            Set<Long> componentFootprint) {
        double sideSign = road.axis() == Direction.Axis.X ? 1.0 : -1.0;
        double sideX = -tangentZ * sideSign;
        double sideZ = tangentX * sideSign;
        double min = roadwayMin(road);
        double max = roadwayMax(road);
        if (max - min < EPS) return false;
        int steps = Math.max(1, (int) Math.ceil((max - min) / 0.5));
        for (int sample = 0; sample <= steps; sample++) {
            double lateral = min + (max - min) * sample / steps;
            double x = point.x() + sideX * lateral;
            double z = point.z() + sideZ * lateral;
            if (!nearFootprint(x, z, componentFootprint)) continue;

            for (RoadSegment other : participants) {
                if (other.id().equals(road.id())) continue;
                RoadBandTester otherTester = testers.get(other.id());
                RoadLateral hit = otherTester == null ? null : otherTester.locate(x, z);
                boolean insideOtherRoadway = isCarriageway(other, hit) || isBicycleLane(other, hit);
                if (insideOtherRoadway
                        && Math.abs(Math.floor(point.y()) + road.surfaceYOffset()
                        - Math.floor(hit.centerY()) - other.surfaceYOffset()) <= SAME_LEVEL_TOLERANCE) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void addApproachOnce(List<JunctionApproach> out, Set<String> emitted,
                                        JunctionApproach candidate) {
        String key = candidate.roadId() + ":" + Math.round(candidate.station() * 4.0)
                + ":" + candidate.atStart();
        if (emitted.add(key)) out.add(candidate);
    }

    private static boolean nearFootprint(double x, double z, Set<Long> footprint) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (footprint.contains(xzKey(bx + dx, bz + dz))) return true;
            }
        }
        return false;
    }

    private static long xzKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    /**
     * 仅进行连续几何判定，不创建方块坐标。这是 P2 的边界：两个有限宽度道路走廊有
     * 非平行、同高、非端点接缝的实际交集时，返回 true。
     */
    public static boolean hasIntersection(RoadSegment a, RoadSegment b) {
        if (a == null || b == null || a.geometryPath().isEmpty() || b.geometryPath().isEmpty()) return false;
        double halfA = Math.max(0.5, a.width() / 2.0);
        double halfB = Math.max(0.5, b.width() / 2.0);
        List<Line> linesA = lines(a);
        List<Line> linesB = lines(b);
        Map<Long, List<Integer>> spatialIndex = buildSpatialIndex(linesB, halfB);
        for (Line la : linesA) {
            Set<Integer> candidates = querySpatialIndex(spatialIndex, la, halfA);
            for (int indexB : candidates) {
                Line lb = linesB.get(indexB);
                if (!expandedBoundsOverlap(la, halfA, lb, halfB)) continue;
                Closest closest = closestLines(la, lb);
                if (isEndpointSeam(a, b, closest)) continue;
                if (Math.abs(closest.yA + a.surfaceYOffset() - closest.yB - b.surfaceYOffset())
                        > SAME_LEVEL_TOLERANCE) continue;
                double combined = halfA + halfB;
                if (closest.distanceSquared > combined * combined + EPS) continue;
                if (isParallel(la, lb)) continue;
                return true;
            }
        }
        return false;
    }

    /** 把一对道路的连续走廊交集转换为方块网格。 */
    public static Set<BlockPos> rasterizePair(RoadSegment a, RoadSegment b) {
        if (a == null || b == null || a.geometryPath().isEmpty() || b.geometryPath().isEmpty()) return Set.of();
        double halfA = Math.max(0.5, a.width() / 2.0);
        double halfB = Math.max(0.5, b.width() / 2.0);
        List<Line> linesA = lines(a);
        List<Line> linesB = lines(b);
        Map<Long, List<Integer>> spatialIndex = buildSpatialIndex(linesB, halfB);
        Set<BlockPos> cells = new LinkedHashSet<>();

        for (Line la : linesA) {
            Set<Integer> candidates = querySpatialIndex(spatialIndex, la, halfA);
            for (int indexB : candidates) {
                Line lb = linesB.get(indexB);
                if (!expandedBoundsOverlap(la, halfA, lb, halfB)) continue;
                Closest closest = closestLines(la, lb);
                if (isEndpointSeam(a, b, closest)) continue;
                if (Math.abs(closest.yA + a.surfaceYOffset() - closest.yB - b.surfaceYOffset())
                        > SAME_LEVEL_TOLERANCE) continue;
                double combined = halfA + halfB;
                if (closest.distanceSquared > combined * combined + EPS) continue;
                if (isParallel(la, lb)) continue;

                // A placed Minecraft block occupies a unit square, not a point. Include
                // candidates whose square intersects both road corridors. This matches
                // RoadBuilder's voxel/supercover placement at oblique edges and prevents
                // thin markings from surviving as one-block fragments at the junction lip.
                double rasterHalfA = halfA + MAX_BLOCK_SUPPORT;
                double rasterHalfB = halfB + MAX_BLOCK_SUPPORT;
                double minX = Math.max(Math.min(la.ax, la.bx) - rasterHalfA,
                        Math.min(lb.ax, lb.bx) - rasterHalfB);
                double maxX = Math.min(Math.max(la.ax, la.bx) + rasterHalfA,
                        Math.max(lb.ax, lb.bx) + rasterHalfB);
                double minZ = Math.max(Math.min(la.az, la.bz) - rasterHalfA,
                        Math.min(lb.az, lb.bz) - rasterHalfB);
                double maxZ = Math.min(Math.max(la.az, la.bz) + rasterHalfA,
                        Math.max(lb.az, lb.bz) + rasterHalfB);
                if (maxX < minX || maxZ < minZ) continue;
                if ((maxX - minX + 1.0) * (maxZ - minZ + 1.0) > MAX_PAIR_CANDIDATE_AREA) continue;

                // RoadMath/VanillaCurveData stores the center of the Minecraft block
                // at (blockX + 0.5, blockZ + 0.5). Rasterization must test the same
                // point. Testing integer BlockPos origins shifts oblique boundaries
                // by half a block and can produce the visible one-row over/underfill.
                // Convert the world-space center bounds back to candidate BlockPos indices.
                int x0 = (int) Math.ceil(minX - 0.5 - EPS);
                int x1 = (int) Math.floor(maxX - 0.5 + EPS);
                int z0 = (int) Math.ceil(minZ - 0.5 - EPS);
                int z1 = (int) Math.floor(maxZ - 0.5 + EPS);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        double centerX = x + 0.5;
                        double centerZ = z + 0.5;
                        Projection pa = project(la, centerX, centerZ);
                        if (!blockIntersectsCorridor(pa, la, halfA)) continue;
                        Projection pb = project(lb, centerX, centerZ);
                        if (!blockIntersectsCorridor(pb, lb, halfB)) continue;
                        double yA = pa.y + a.surfaceYOffset();
                        double yB = pb.y + b.surfaceYOffset();
                        if (Math.abs(yA - yB) > SAME_LEVEL_TOLERANCE) continue;
                        int y = (int) Math.floor((yA + yB) * 0.5);
                        cells.add(new BlockPos(x, y, z));
                    }
                }
            }
        }
        return cells;
    }


    /**
     * Ignore only the local overlap around a shared logical endpoint. Do not suppress a
     * second, genuine crossing elsewhere on two curved segments which happen to share one
     * endpoint. RoadBuilder's exact sweep samples extend half a block beyond the logical
     * endpoints, so the closest centreline points are allowed a 1.75-block neighborhood.
     */
    private static boolean isEndpointSeam(RoadSegment a, RoadSegment b, Closest closest) {
        BlockPos[] aEnds = {a.start(), a.end()};
        BlockPos[] bEnds = {b.start(), b.end()};
        final double endpointPairToleranceSquared = 1.25 * 1.25;
        final double closestPointToleranceSquared = 1.75 * 1.75;
        // A shared endpoint is a continuation only when the inward tangents form a smooth,
        // opposite pair at the same level. The template/profile may differ across a transition;
        // that still does not turn an end-to-end road seam into a one-cell junction.
        // Perpendicular T/crossing approaches remain real intersections.
        for (BlockPos pa : aEnds) {
            if (pa == null) continue;
            for (BlockPos pb : bEnds) {
                if (pb == null) continue;
                double endpointDx = pa.getX() - pb.getX();
                double endpointDz = pa.getZ() - pb.getZ();
                double endpointDy = (pa.getY() + a.surfaceYOffset())
                        - (pb.getY() + b.surfaceYOffset());
                if (endpointDx * endpointDx + endpointDz * endpointDz > endpointPairToleranceSquared + EPS
                        || Math.abs(endpointDy) > SAME_LEVEL_TOLERANCE) continue;

                double[] directionA = inwardDirection(a, pa);
                double[] directionB = inwardDirection(b, pb);
                if (directionA == null || directionB == null) continue;
                double tangentDot = directionA[0] * directionB[0] + directionA[1] * directionB[1];
                // A 22-degree maximum deviation preserves the existing shallow curved-road
                // seam behaviour while allowing true non-collinear endpoint intersections.
                if (tangentDot > -0.9238795325) continue;

                double ax = pa.getX() + 0.5, az = pa.getZ() + 0.5;
                double bx = pb.getX() + 0.5, bz = pb.getZ() + 0.5;
                double daX = closest.xA - ax, daZ = closest.zA - az;
                double dbX = closest.xB - bx, dbZ = closest.zB - bz;
                if (daX * daX + daZ * daZ <= closestPointToleranceSquared
                        && dbX * dbX + dbZ * dbZ <= closestPointToleranceSquared) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Unit tangent pointing from the selected logical endpoint into the road segment. */
    private static double[] inwardDirection(RoadSegment road, BlockPos endpoint) {
        List<RoadPoint> points = road.geometryPath();
        if (points.size() < 2) return null;
        boolean atStart = endpoint.getX() == road.start().getX()
                && endpoint.getZ() == road.start().getZ();
        RoadPoint from = atStart ? points.get(0) : points.get(points.size() - 1);
        RoadPoint to = atStart ? points.get(1) : points.get(points.size() - 2);
        double dx = to.x() - from.x();
        double dz = to.z() - from.z();
        double length = Math.hypot(dx, dz);
        if (length < EPS) return null;
        return new double[]{dx / length, dz / length};
    }

    private static List<Line> lines(RoadSegment road) {
        List<RoadPoint> points = road.geometryPath();
        double sideSign = road.axis() == Direction.Axis.X ? 1.0 : -1.0;
        List<Line> result = new ArrayList<>();
        // New segments persist the exact samples consumed by RoadBuilder, including its
        // half-block endpoint extension. Older saved roads carry a sampled centreline only.
        boolean legacyEndpointAllowance = !road.exactSweepGeometry();
        if (points.size() == 1) {
            RoadPoint p = points.get(0);
            result.add(new Line(p.x(), p.z(), p.x(), p.z(), p.y(), p.y(), sideSign,
                    legacyEndpointAllowance, legacyEndpointAllowance));
            return result;
        }
        for (int i = 0; i + 1 < points.size(); i++) {
            RoadPoint p = points.get(i);
            RoadPoint q = points.get(i + 1);
            result.add(new Line(p.x(), p.z(), q.x(), q.z(), p.y(), q.y(), sideSign,
                    i == 0 && legacyEndpointAllowance,
                    i == points.size() - 2 && legacyEndpointAllowance));
        }
        return result;
    }

    private static Map<Long, List<Integer>> buildSpatialIndex(List<Line> lines, double halfWidth) {
        Map<Long, List<Integer>> index = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            int minBucketX = bucket(Math.min(line.ax, line.bx) - halfWidth);
            int maxBucketX = bucket(Math.max(line.ax, line.bx) + halfWidth);
            int minBucketZ = bucket(Math.min(line.az, line.bz) - halfWidth);
            int maxBucketZ = bucket(Math.max(line.az, line.bz) + halfWidth);
            for (int bx = minBucketX; bx <= maxBucketX; bx++) {
                for (int bz = minBucketZ; bz <= maxBucketZ; bz++) {
                    index.computeIfAbsent(bucketKey(bx, bz), ignored -> new ArrayList<>()).add(i);
                }
            }
        }
        return index;
    }

    private static Set<Integer> querySpatialIndex(Map<Long, List<Integer>> index, Line line, double halfWidth) {
        Set<Integer> result = new HashSet<>();
        int minBucketX = bucket(Math.min(line.ax, line.bx) - halfWidth);
        int maxBucketX = bucket(Math.max(line.ax, line.bx) + halfWidth);
        int minBucketZ = bucket(Math.min(line.az, line.bz) - halfWidth);
        int maxBucketZ = bucket(Math.max(line.az, line.bz) + halfWidth);
        for (int bx = minBucketX; bx <= maxBucketX; bx++) {
            for (int bz = minBucketZ; bz <= maxBucketZ; bz++) {
                List<Integer> values = index.get(bucketKey(bx, bz));
                if (values != null) result.addAll(values);
            }
        }
        return result;
    }

    private static int bucket(double coordinate) {
        return (int) Math.floor(coordinate / SPATIAL_BUCKET_SIZE);
    }

    private static long bucketKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private static boolean expandedBoundsOverlap(Line a, double halfA, Line b, double halfB) {
        return Math.max(Math.min(a.ax, a.bx) - halfA, Math.min(b.ax, b.bx) - halfB)
                        <= Math.min(Math.max(a.ax, a.bx) + halfA, Math.max(b.ax, b.bx) + halfB)
                && Math.max(Math.min(a.az, a.bz) - halfA, Math.min(b.az, b.bz) - halfB)
                        <= Math.min(Math.max(a.az, a.bz) + halfA, Math.max(b.az, b.bz) + halfB);
    }

    private static boolean isParallel(Line a, Line b) {
        double adx = a.bx - a.ax, adz = a.bz - a.az;
        double bdx = b.bx - b.ax, bdz = b.bz - b.az;
        double al = Math.hypot(adx, adz), bl = Math.hypot(bdx, bdz);
        if (al < EPS || bl < EPS) return false;
        double cross = (adx * bdz - adz * bdx) / (al * bl);
        // 只跳过真正平行的线段；很浅的非零夹角仍然是有效交会。
        return Math.abs(cross) < 1.0E-6;
    }

    private static Closest closestLines(Line a, Line b) {
        double ux = a.bx - a.ax, uz = a.bz - a.az;
        double vx = b.bx - b.ax, vz = b.bz - b.az;
        double wx = a.ax - b.ax, wz = a.az - b.az;
        double aa = ux * ux + uz * uz;
        double bb = ux * vx + uz * vz;
        double cc = vx * vx + vz * vz;
        double dd = ux * wx + uz * wz;
        double ee = vx * wx + vz * wz;
        double denom = aa * cc - bb * bb;
        double sN, sD = denom, tN, tD = denom;

        if (aa < EPS && cc < EPS) {
            return new Closest(wx * wx + wz * wz, a.ay, b.ay,
                    a.ax, a.az, b.ax, b.az);
        }
        if (aa < EPS) {
            sN = 0; sD = 1; tN = ee; tD = cc;
        } else if (cc < EPS) {
            tN = 0; tD = 1; sN = -dd; sD = aa;
        } else {
            if (denom < EPS * EPS) {
                sN = 0; sD = 1; tN = ee; tD = cc;
            } else {
                sN = bb * ee - cc * dd;
                tN = aa * ee - bb * dd;
                if (sN < 0) { sN = 0; tN = ee; tD = cc; }
                else if (sN > sD) { sN = sD; tN = ee + bb; tD = cc; }
            }
            if (tN < 0) {
                tN = 0;
                if (-dd < 0) sN = 0;
                else if (-dd > aa) sN = sD;
                else { sN = -dd; sD = aa; }
            } else if (tN > tD) {
                tN = tD;
                double value = -dd + bb;
                if (value < 0) sN = 0;
                else if (value > aa) sN = sD;
                else { sN = value; sD = aa; }
            }
        }
        double sc = Math.abs(sN) < EPS ? 0 : sN / sD;
        double tc = Math.abs(tN) < EPS ? 0 : tN / tD;
        double xA = a.ax + sc * ux;
        double zA = a.az + sc * uz;
        double xB = b.ax + tc * vx;
        double zB = b.az + tc * vz;
        double dx = xA - xB;
        double dz = zA - zB;
        return new Closest(dx * dx + dz * dz,
                a.ay + (a.by - a.ay) * sc,
                b.ay + (b.by - b.ay) * tc,
                xA, zA, xB, zB);
    }

    private static Projection project(Line line, double x, double z) {
        double dx = line.bx - line.ax, dz = line.bz - line.az;
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < EPS) {
            double ox = x - line.ax, oz = z - line.az;
            return new Projection(0, 0, ox * ox + oz * oz, line.ay, x, z);
        }
        // Keep the projection parameter unclamped. The tested block is a square, so it
        // can touch a finite sweep segment even when its centre projects just beyond an
        // endpoint. Clamping here would lose the tangent-direction support at joins.
        double rawT = ((x - line.ax) * dx + (z - line.az) * dz) / lengthSquared;
        double px = line.ax + dx * rawT, pz = line.az + dz * rawT;
        double ox = x - px, oz = z - pz;
        double lateral = (dx * oz - dz * ox) / Math.sqrt(lengthSquared) * line.sideSign;
        double clampedT = Math.max(0.0, Math.min(1.0, rawT));
        double cx = line.ax + dx * clampedT, cz = line.az + dz * clampedT;
        double ex = x - cx, ez = z - cz;
        return new Projection(rawT, lateral, ex * ex + ez * ez,
                line.ay + (line.by - line.ay) * clampedT, x, z);
    }

    /**
     * 判断 Minecraft 单位方块是否与当前扫掠线段的实际体素覆盖相交。
     *
     * <p>道路生成器不是简单地对中心线做点采样：它把模板的每一条横向轨迹通过
     * 3D supercover 写入世界，恰好接触网格边/角的方块也会被写入。因此这里必须
     * 使用闭边界（<=），并同时考虑方块沿道路切线和法线方向的投影半径。旧实现
     * 只检查法向距离且要求投影落在 [0,1]，会漏掉恰好接触采样段端点的体素，
     * 于是路口边缘会残留少量原道路方块。</p>
     *
     * <p>halfWidth = width/2。模板横向轨迹中心最外侧位于 width/2 - 0.5；单位
     * 方块在任意方向上的支撑半径由轴对齐正方形的支撑函数给出。切线、法线、世界
     * X/Z 四个分离轴共同构成方块与扫掠矩形相交的 SAT 判定。</p>
     */
    private static boolean blockIntersectsCorridor(Projection p, Line line, double halfWidth) {
        double dx = line.bx - line.ax;
        double dz = line.bz - line.az;
        double length = Math.hypot(dx, dz);
        if (length < EPS) {
            // 退化采样段只在整条道路的真正端点处有意义。
            if (!line.capStart && !line.capEnd) return false;
            double halfTrack = Math.max(0.0, halfWidth - 0.5);
            double radius = halfTrack + MAX_BLOCK_SUPPORT;
            return p.distanceSquared <= radius * radius + EPS;
        }

        double tx = dx / length;
        double tz = dz / length;
        double nx = -tz;
        double nz = tx;
        double supportT = 0.5 * (Math.abs(tx) + Math.abs(tz));
        double supportN = 0.5 * (Math.abs(nx) + Math.abs(nz));
        double halfTrack = Math.max(0.0, halfWidth - 0.5);

        // p.t is the unclamped projection parameter, so longitudinal distance is
        // measured against the infinite line. Square support allows contact beyond
        // either sample endpoint; adjacent sweep segments therefore join without gaps.
        double along = p.t * length;
        double startAllowance = supportT;
        double endAllowance = supportT;
        if (line.capStart) startAllowance += 0.5;
        if (line.capEnd) endAllowance += 0.5;
        if (along < -startAllowance - EPS || along > length + endAllowance + EPS) {
            return false;
        }

        if (Math.abs(p.lateral) > halfTrack + supportN + EPS) {
            return false;
        }

        // Remaining SAT axes: world X and Z. The road sweep rectangle has half-width
        // halfTrack along its normal; the tested Minecraft block has half-size 0.5.
        double roadExtentX = halfTrack * Math.abs(nx);
        double roadExtentZ = halfTrack * Math.abs(nz);
        double startExtension = line.capStart ? 0.5 : 0.0;
        double endExtension = line.capEnd ? 0.5 : 0.0;
        double boundAx = line.ax - startExtension * tx;
        double boundAz = line.az - startExtension * tz;
        double boundBx = line.bx + endExtension * tx;
        double boundBz = line.bz + endExtension * tz;
        double minX = Math.min(boundAx, boundBx) - roadExtentX - 0.5;
        double maxX = Math.max(boundAx, boundBx) + roadExtentX + 0.5;
        double minZ = Math.min(boundAz, boundBz) - roadExtentZ - 0.5;
        double maxZ = Math.max(boundAz, boundBz) + roadExtentZ + 0.5;
        // p.blockX/Z are the exact (x+0.5,z+0.5) block-centre coordinates tested
        // by the rasterizer.
        return p.blockX >= minX - EPS && p.blockX <= maxX + EPS
                && p.blockZ >= minZ - EPS && p.blockZ <= maxZ + EPS;
    }

    private static List<JunctionPlan> connectedComponents(Map<BlockPos, Set<UUID>> cellRoadIds) {
        if (cellRoadIds.isEmpty()) return List.of();
        Set<BlockPos> remaining = new HashSet<>(cellRoadIds.keySet());
        List<JunctionPlan> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            BlockPos seed = remaining.iterator().next();
            remaining.remove(seed);
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            List<BlockPos> component = new ArrayList<>();
            Set<UUID> componentRoadIds = new LinkedHashSet<>();
            queue.add(seed);
            while (!queue.isEmpty()) {
                BlockPos current = queue.removeFirst();
                component.add(current);
                componentRoadIds.addAll(cellRoadIds.getOrDefault(current, Set.of()));
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        for (int dy = -1; dy <= 1; dy++) {
                            BlockPos neighbour = new BlockPos(current.getX() + dx,
                                    current.getY() + dy, current.getZ() + dz);
                            if (remaining.remove(neighbour)) queue.addLast(neighbour);
                        }
                    }
                }
            }
            result.add(new JunctionPlan(componentRoadIds, component));
        }
        return List.copyOf(result);
    }

    private record Line(double ax, double az, double bx, double bz,
                        double ay, double by, double sideSign,
                        boolean capStart, boolean capEnd) { }
    private record Closest(double distanceSquared, double yA, double yB,
                           double xA, double zA, double xB, double zB) { }
    private record Projection(double t, double lateral, double distanceSquared, double y,
                              double blockX, double blockZ) { }
}
