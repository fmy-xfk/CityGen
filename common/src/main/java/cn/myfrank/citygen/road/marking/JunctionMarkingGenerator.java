package cn.myfrank.citygen.road.marking;

import cn.myfrank.citygen.road.RoadPoint;
import cn.myfrank.citygen.road.RoadSegment;
import cn.myfrank.citygen.road.RoadTemplateManager;
import cn.myfrank.citygen.road.junction.JunctionApproach;
import cn.myfrank.citygen.road.junction.JunctionPlan;
import cn.myfrank.citygen.road.junction.JunctionRasterizer;
import cn.myfrank.citygen.road.junction.RoadMaterialResolver;
import cn.myfrank.citygen.road.RoadBlockRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Generates one longitudinal zebra crossing per approach, clears old markings, and draws a right-half stop line. */
public final class JunctionMarkingGenerator {
    private static final double EPS = 1.0E-9;

    /** One zebra crossing is generated per physical approach, not repeated transverse bands. */
    private static final double CROSSWALK_START_DISTANCE = 1.5;
    /** Each zebra stripe is three blocks long in the direction of traffic. */
    private static final int CROSSWALK_STRIPE_LENGTH = 3;
    /** A one-block longitudinal gap follows the crossing before the stop line. */
    private static final double STOP_LINE_DISTANCE = 5.5;
    /** Sample curved lane-marking tracks densely enough to match RoadBuilder's sweep path. */
    private static final double ERASE_SAMPLE_STEP = 0.25;

    private JunctionMarkingGenerator() { }

    public record Generated(Map<BlockPos, BlockState> blocks,
                            Map<UUID, Set<BlockPos>> erasePositions) {
        public Generated {
            blocks = Map.copyOf(blocks);
            Map<UUID, Set<BlockPos>> copy = new HashMap<>();
            erasePositions.forEach((id, positions) -> copy.put(id, Set.copyOf(positions)));
            erasePositions = Map.copyOf(copy);
        }
    }

    public static Generated generate(JunctionPlan plan, Map<UUID, RoadSegment> roads) {
        Map<BlockPos, BlockState> result = new HashMap<>();
        Map<UUID, Set<BlockPos>> erase = new HashMap<>();
        if (plan == null || roads == null) return new Generated(result, erase);

        // Keep all approaches for cleanup (separate road pieces can share one physical entry),
        // but deduplicate the actual painted crossing by world position and outward direction.
        // This prevents a split road from drawing two zebra groups at the same entrance.
        List<ApproachCandidate> candidates = new java.util.ArrayList<>();
        for (JunctionApproach approach : plan.approaches()) {
            RoadSegment road = roads.get(approach.roadId());
            if (road == null || road.geometryPath().size() < 2) continue;
            Pose edgePose = atStation(road, approach.station());
            if (edgePose == null) continue;
            double outward = approach.atStart() ? -1.0 : 1.0;
            double available = approach.atStart()
                    ? approach.station() : Math.max(0.0, road.geometryLength() - approach.station());
            candidates.add(new ApproachCandidate(approach, road, edgePose,
                    edgePose.tx * outward, edgePose.tz * outward, available));
        }
        candidates.sort(java.util.Comparator.comparingDouble(ApproachCandidate::available).reversed());
        List<ApproachCandidate> paintedApproaches = new java.util.ArrayList<>();

        for (ApproachCandidate candidate : candidates) {
            JunctionApproach approach = candidate.approach();
            RoadSegment road = candidate.road();
            double localSideSign = road.axis() == Direction.Axis.X ? 1.0 : -1.0;
            double roadwayMin = JunctionRasterizer.roadwayMin(road);
            double roadwayMax = JunctionRasterizer.roadwayMax(road);
            if (roadwayMax - roadwayMin < 1.0 - EPS) continue;

            double availableApproach = candidate.available();
            boolean hasCrosswalkRoom = availableApproach
                    >= CROSSWALK_START_DISTANCE + CROSSWALK_STRIPE_LENGTH - 0.5 + EPS;
            if (!hasCrosswalkRoom) continue;
            boolean hasStopLineRoom = availableApproach >= STOP_LINE_DISTANCE + 0.5 - EPS;

            int markingYOffset = RoadMaterialResolver.yOffset(road, RoadBlockRole.ROAD_MARKING);
            BlockState marking = RoadMaterialResolver.state(road, RoadBlockRole.ROAD_MARKING,
                    Blocks.WHITE_CONCRETE.defaultBlockState());
            JunctionRasterizer.RoadBandTester bandTester = JunctionRasterizer.tester(road);
            Set<Integer> markingTracks = roadMarkingTracks(road);

            // Clear the whole non-sidewalk roadway strip throughout the zebra footprint and
            // stop-line row. JunctionBuilder only removes cells whose current state is assigned
            // ROAD_MARKING, so this also cleans obsolete zebra stripes from earlier generator
            // versions without deleting ordinary pavement. Run it for every road piece even
            // when its physical approach duplicates another piece in the same junction.
            double clearStartDistance = Math.max(0.0, CROSSWALK_START_DISTANCE - 1.0);
            double clearEndDistance = hasStopLineRoom
                    ? STOP_LINE_DISTANCE + 0.5
                    : CROSSWALK_START_DISTANCE + CROSSWALK_STRIPE_LENGTH;
            Set<BlockPos> eraseAtAllHeights = erase.computeIfAbsent(road.id(), ignored -> new HashSet<>());
            Set<BlockPos> eraseAtMarkingHeight = new HashSet<>();
            rasterizeMarkingCorridor(eraseAtMarkingHeight, road, approach,
                    localSideSign, roadwayMin, roadwayMax, markingYOffset,
                    clearStartDistance, clearEndDistance);

            int minRoleY = Math.min(road.surfaceYOffset(), road.maxBlockYOffset());
            int maxRoleY = Math.max(road.surfaceYOffset(), road.maxBlockYOffset());
            for (BlockPos pos : eraseAtMarkingHeight) {
                int surfaceBaseY = pos.getY() - markingYOffset;
                for (int dy = minRoleY; dy <= maxRoleY; dy++) {
                    eraseAtAllHeights.add(new BlockPos(pos.getX(), surfaceBaseY + dy, pos.getZ()));
                }
            }

            // Avoid painting the same physical approach twice when multiple saved road segments
            // meet at a construction seam. Cleanup above still runs for every segment.
            if (isDuplicatePhysicalApproach(candidate, paintedApproaches)) continue;
            paintedApproaches.add(candidate);

            // Zebra stripes run PARALLEL to traffic. Each stripe occupies three consecutive
            // longitudinal block centres and one lateral template track. Adjacent tracks remain
            // blank, while a marking track and one track on either side are reserved as clearance.
            int firstRoadwayTrack = (int) Math.ceil(roadwayMin + (road.width() - 1) * 0.5 - EPS);
            for (int track = 0; track < road.width(); track++) {
                double lateral = track - (road.width() - 1) * 0.5;
                if (lateral < roadwayMin - EPS || lateral > roadwayMax + EPS) continue;
                if (((track - firstRoadwayTrack) & 1) != 0) continue;
                if (isReservedByRoadMarking(track, markingTracks)) continue;
                rasterizeLongitudinalStripe(result, road, approach, localSideSign, lateral,
                        bandTester, roadwayMin, roadwayMax, markingYOffset, markingTracks, marking);
            }

            // Paint only the approaching driver's right half. The entire stop-line row was
            // cleared above, so no old centre/yellow/white line remains on the unmarked half.
            if (hasStopLineRoom) {
                double stopStation = approach.station()
                        + (approach.atStart() ? -1.0 : 1.0) * STOP_LINE_DISTANCE;
                Pose stopPose = atStation(road, stopStation);
                if (stopPose != null) {
                    int stopY = floor(stopPose.y) + markingYOffset;
                    double outwardSign = approach.atStart() ? -1.0 : 1.0;
                    double physicalRightInTemplate = outwardSign * localSideSign;
                    double roadwayMiddle = (roadwayMin + roadwayMax) * 0.5;
                    double stopMin = physicalRightInTemplate > 0.0 ? roadwayMiddle : roadwayMin;
                    double stopMax = physicalRightInTemplate > 0.0 ? roadwayMax : roadwayMiddle;
                    if (stopMax - stopMin >= 0.5 - EPS) {
                        double sideX = -stopPose.tz * localSideSign;
                        double sideZ = stopPose.tx * localSideSign;
                        rasterizeTransverseLine(result, road, stopPose, sideX, sideZ,
                                bandTester, stopMin, stopMax, stopY, marking);
                    }
                }
            }
        }
        return new Generated(result, erase);
    }

    private static boolean isDuplicatePhysicalApproach(ApproachCandidate candidate,
                                                        List<ApproachCandidate> accepted) {
        for (ApproachCandidate other : accepted) {
            double dx = candidate.edgePose().x - other.edgePose().x;
            double dz = candidate.edgePose().z - other.edgePose().z;
            double dy = candidate.edgePose().y - other.edgePose().y;
            if (dx * dx + dz * dz > 1.0 || Math.abs(dy) > 0.5) continue;
            double dot = candidate.outwardX() * other.outwardX()
                    + candidate.outwardZ() * other.outwardZ();
            if (dot >= 0.95) return true;
        }
        return false;
    }

    private static boolean isReservedByRoadMarking(int track, Set<Integer> markingTracks) {
        for (int markingTrack : markingTracks) {
            if (Math.abs(track - markingTrack) <= 1) return true;
        }
        return false;
    }

    private static void rasterizeLongitudinalStripe(Map<BlockPos, BlockState> out, RoadSegment road,
                                                     JunctionApproach approach, double localSideSign,
                                                     double lateral,
                                                     JunctionRasterizer.RoadBandTester bandTester,
                                                     double roadwayMin, double roadwayMax,
                                                     int markingYOffset, Set<Integer> markingTracks,
                                                     BlockState state) {
        if (out == null || road == null || approach == null) return;
        double outward = approach.atStart() ? -1.0 : 1.0;
        double startDistance = CROSSWALK_START_DISTANCE;
        double endDistance = startDistance + CROSSWALK_STRIPE_LENGTH - 1.0;
        int samples = Math.max(2, (int) Math.ceil((endDistance - startDistance) / ERASE_SAMPLE_STEP));
        Set<BlockPos> cells = new HashSet<>();
        double previousX = 0.0;
        double previousZ = 0.0;
        boolean hasPrevious = false;

        for (int sample = 0; sample <= samples; sample++) {
            double distance = startDistance + (endDistance - startDistance) * sample / samples;
            Pose pose = atStation(road, approach.station() + outward * distance);
            if (pose == null) continue;
            double sideX = -pose.tz * localSideSign;
            double sideZ = pose.tx * localSideSign;
            double x = pose.x + sideX * lateral;
            double z = pose.z + sideZ * lateral;
            int y = floor(pose.y) + markingYOffset;
            if (!hasPrevious) {
                cells.add(new BlockPos(floor(x), y, floor(z)));
                hasPrevious = true;
            } else {
                rasterizeSupercoverLine(cells, previousX, previousZ, x, z, y);
            }
            previousX = x;
            previousZ = z;
        }

        for (BlockPos cell : cells) {
            if (!isWithinLateralRange(road, bandTester, cell, roadwayMin, roadwayMax)) continue;
            if (!isTrackClearOfMarkings(road, bandTester, cell, markingTracks)) continue;
            out.put(cell, state);
        }
    }

    private static boolean isTrackClearOfMarkings(RoadSegment road,
                                                   JunctionRasterizer.RoadBandTester tester,
                                                   BlockPos cell, Set<Integer> markingTracks) {
        if (markingTracks.isEmpty()) return true;
        JunctionRasterizer.RoadLateral hit = tester.locate(cell.getX() + 0.5, cell.getZ() + 0.5);
        if (hit == null) return false;
        int nearestTrack = (int) Math.round(hit.lateral() + (road.width() - 1) * 0.5);
        return !isReservedByRoadMarking(nearestTrack, markingTracks);
    }

    private static void rasterizeMarkingCorridor(Set<BlockPos> out, RoadSegment road,
                                                  JunctionApproach approach, double localSideSign,
                                                  double roadwayMin, double roadwayMax,
                                                  int markingYOffset,
                                                  double startDistance, double endDistance) {
        if (out == null || road == null || approach == null) return;
        double outward = approach.atStart() ? -1.0 : 1.0;
        double halfSide = (road.width() - 1) * 0.5;
        JunctionRasterizer.RoadBandTester tester = JunctionRasterizer.tester(road);
        int samples = Math.max(1, (int) Math.ceil((endDistance - startDistance) / ERASE_SAMPLE_STEP));

        // Erase candidates across every lateral roadway track, not just previously recorded
        // marking tracks. This catches old generated zebra blocks as well as template lines;
        // JunctionBuilder filters by ROAD_MARKING role before changing any world block.
        for (int track = 0; track < road.width(); track++) {
            double lateral = track - halfSide;
            if (lateral < roadwayMin - EPS || lateral > roadwayMax + EPS) continue;
            double previousX = 0.0;
            double previousZ = 0.0;
            boolean hasPrevious = false;
            Set<BlockPos> trackCells = new HashSet<>();
            for (int sample = 0; sample <= samples; sample++) {
                double distance = startDistance + (endDistance - startDistance) * sample / samples;
                Pose pose = atStation(road, approach.station() + outward * distance);
                if (pose == null) continue;
                double sideX = -pose.tz * localSideSign;
                double sideZ = pose.tx * localSideSign;
                double x = pose.x + sideX * lateral;
                double z = pose.z + sideZ * lateral;
                int y = floor(pose.y) + markingYOffset;
                if (!hasPrevious) {
                    trackCells.add(new BlockPos(floor(x), y, floor(z)));
                    hasPrevious = true;
                } else {
                    rasterizeSupercoverLine(trackCells, previousX, previousZ, x, z, y);
                }
                previousX = x;
                previousZ = z;
            }
            for (BlockPos pos : trackCells) {
                if (isRoadwayOnly(road, tester, pos)) out.add(pos);
            }
        }
    }

    private static Set<Integer> roadMarkingTracks(RoadSegment road) {
        Set<Integer> tracks = new HashSet<>(road.roadMarkingTracks());
        if (!tracks.isEmpty()) return tracks;
        // Backwards compatibility: older saved roads did not persist track indices.
        RoadTemplateManager.get(road.templateName()).ifPresent(template -> {
            boolean alongX = template.axis() == Direction.Axis.X;
            template.blocks().stream()
                    .filter(block -> block.hasRole(RoadBlockRole.ROAD_MARKING))
                    .map(block -> alongX ? block.z() : block.x())
                    .forEach(tracks::add);
        });
        return tracks;
    }

    private static boolean isRoadwayOnly(RoadSegment road, JunctionRasterizer.RoadBandTester tester,
                                         BlockPos pos) {
        return isWithinLateralRange(road, tester, pos,
                JunctionRasterizer.roadwayMin(road), JunctionRasterizer.roadwayMax(road));
    }

    private static boolean isWithinLateralRange(RoadSegment road, JunctionRasterizer.RoadBandTester tester,
                                                BlockPos pos, double lateralMin, double lateralMax) {
        if (road == null || tester == null || pos == null) return false;
        JunctionRasterizer.RoadLateral hit = tester.locate(pos.getX() + 0.5, pos.getZ() + 0.5);
        return hit != null && hit.lateral() >= lateralMin - EPS && hit.lateral() <= lateralMax + EPS;
    }

    private static void rasterizeTransverseLine(Map<BlockPos, BlockState> out, RoadSegment road,
                                                Pose pose, double sideX, double sideZ,
                                                JunctionRasterizer.RoadBandTester bandTester,
                                                double lateralMin, double lateralMax,
                                                int y, BlockState state) {
        double previousX = 0.0;
        double previousZ = 0.0;
        boolean hasPrevious = false;
        double halfSide = (road.width() - 1) * 0.5;
        Set<BlockPos> candidate = new HashSet<>();
        for (int track = 0; track < road.width(); track++) {
            double lateral = track - halfSide;
            if (lateral < lateralMin - EPS || lateral > lateralMax + EPS) continue;
            double x = pose.x + sideX * lateral;
            double z = pose.z + sideZ * lateral;
            if (!hasPrevious) {
                candidate.add(new BlockPos(floor(x), y, floor(z)));
                hasPrevious = true;
            } else {
                rasterizeSupercoverLine(candidate, previousX, previousZ, x, z, y);
            }
            previousX = x;
            previousZ = z;
        }
        for (BlockPos pos : candidate) {
            if (isWithinLateralRange(road, bandTester, pos, lateralMin, lateralMax)) out.put(pos, state);
        }
    }

    private static void rasterizeSupercoverLine(Set<BlockPos> out,
                                                double x0, double z0, double x1, double z1, int y) {
        Map<BlockPos, BlockState> temp = new HashMap<>();
        rasterizeSupercoverLine(temp, x0, z0, x1, z1, y, Blocks.WHITE_CONCRETE.defaultBlockState());
        out.addAll(temp.keySet());
    }

    /** 2D supercover of a line; corner touches include all adjacent cells. */
    private static void rasterizeSupercoverLine(Map<BlockPos, BlockState> out,
                                                double x0, double z0, double x1, double z1,
                                                int y, BlockState state) {
        int x = floor(x0), z = floor(z0);
        int endX = floor(x1), endZ = floor(z1);
        out.put(new BlockPos(x, y, z), state);
        if (x == endX && z == endZ) return;

        double dx = x1 - x0;
        double dz = z1 - z0;
        int stepX = Double.compare(dx, 0.0);
        int stepZ = Double.compare(dz, 0.0);
        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        double tMaxX = firstBoundaryT(x0, x, stepX, dx);
        double tMaxZ = firstBoundaryT(z0, z, stepZ, dz);

        while (x != endX || z != endZ) {
            double nextT = Math.min(tMaxX, tMaxZ);
            boolean crossX = Math.abs(tMaxX - nextT) <= EPS;
            boolean crossZ = Math.abs(tMaxZ - nextT) <= EPS;
            if (crossX && crossZ) {
                out.put(new BlockPos(x + stepX, y, z), state);
                out.put(new BlockPos(x, y, z + stepZ), state);
                out.put(new BlockPos(x + stepX, y, z + stepZ), state);
                x += stepX;
                z += stepZ;
                tMaxX += tDeltaX;
                tMaxZ += tDeltaZ;
            } else if (crossX) {
                x += stepX;
                tMaxX += tDeltaX;
                out.put(new BlockPos(x, y, z), state);
            } else if (crossZ) {
                z += stepZ;
                tMaxZ += tDeltaZ;
                out.put(new BlockPos(x, y, z), state);
            } else {
                break;
            }
        }
    }

    private static double firstBoundaryT(double coordinate, int cell, int step, double delta) {
        if (step == 0) return Double.POSITIVE_INFINITY;
        double boundary = step > 0 ? cell + 1.0 : cell;
        return (boundary - coordinate) / delta;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static Pose atStation(RoadSegment road, double station) {
        List<RoadPoint> points = road.geometryPath();
        if (points.isEmpty()) return null;
        double total = road.geometryLength();
        double target = Math.max(0.0, Math.min(total, station));
        double remaining = target;
        for (int i = 0; i + 1 < points.size(); i++) {
            RoadPoint a = points.get(i), b = points.get(i + 1);
            double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z();
            double length = Math.hypot(dx, dz);
            if (length < EPS) continue;
            if (remaining <= length || i == points.size() - 2) {
                double t = Math.max(0.0, Math.min(1.0, remaining / length));
                double tx = dx / length, tz = dz / length;
                return new Pose(a.x() + dx * t, a.y() + dy * t, a.z() + dz * t, tx, tz);
            }
            remaining -= length;
        }
        if (points.size() == 1) {
            RoadPoint point = points.get(0);
            return new Pose(point.x(), point.y(), point.z(), 0.0, 1.0);
        }
        return null;
    }

    private record ApproachCandidate(JunctionApproach approach, RoadSegment road, Pose edgePose,
                                     double outwardX, double outwardZ, double available) { }
    private record Pose(double x, double y, double z, double tx, double tz) { }
}
