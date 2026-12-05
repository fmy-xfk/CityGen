package cn.myfrank.citygen.road.junction;

import cn.myfrank.citygen.road.RoadBlockRole;
import cn.myfrank.citygen.road.RoadSegment;
import cn.myfrank.citygen.road.marking.JunctionMarkingGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** P4-P6 junction generation: carriageway/sidewalk classification, curbs and markings. */
public final class JunctionBuilder {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState DEFAULT_SURFACE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEFAULT_SIDEWALK = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState DEFAULT_MARKING = Blocks.WHITE_CONCRETE.defaultBlockState();

    private JunctionBuilder() { }

    /** Build all supplied plans. Returns the number of changed world blocks. */
    public static int build(ServerLevel level, List<JunctionPlan> plans, List<RoadSegment> roads) {
        if (level == null || plans == null || plans.isEmpty()) return 0;
        Map<UUID, RoadSegment> byId = new HashMap<>();
        if (roads != null) for (RoadSegment road : roads) if (road != null) byId.put(road.id(), road);

        int changed = 0;
        for (JunctionPlan plan : plans) {
            List<RoadSegment> participants = plan.roadIds().stream().map(byId::get)
                    .filter(java.util.Objects::nonNull)
                    .sorted(Comparator.comparing(RoadSegment::templateName)
                            .thenComparing(road -> road.id().toString())).toList();
            if (participants.isEmpty()) continue;

            RoadSegment surfaceSource = participants.stream()
                    .filter(road -> RoadMaterialResolver.hasRole(road, RoadBlockRole.ROAD_SURFACE))
                    .findFirst().orElse(participants.get(0));
            BlockState unifiedSurface = RoadMaterialResolver.state(surfaceSource,
                    RoadBlockRole.ROAD_SURFACE, DEFAULT_SURFACE);
            Map<UUID, JunctionRasterizer.RoadBandTester> testers = new HashMap<>();
            for (RoadSegment road : participants) testers.put(road.id(), JunctionRasterizer.tester(road));
            Set<BlockPos> surfaceCells = new LinkedHashSet<>();
            Set<BlockPos> bicycleLaneCells = new LinkedHashSet<>();
            Set<BlockPos> sidewalkCells = new LinkedHashSet<>();
            Map<BlockPos, RoadSegment> bicycleLaneSources = new HashMap<>();
            Map<BlockPos, RoadSegment> sidewalkSources = new HashMap<>();

            // P4: classify every cell in the full road-overlap mask. The union of carriageways
            // forms the drivable junction; the remaining overlap is the sidewalk corner area.
            for (BlockPos cell : plan.cells()) {
                CellClassification classification = classify(cell, participants, testers);
                if (classification.carriageway) {
                    surfaceCells.add(cell);
                } else if (classification.bicycleLaneRoad != null) {
                    bicycleLaneCells.add(cell);
                    bicycleLaneSources.put(cell, classification.bicycleLaneRoad);
                } else if (classification.sidewalkRoad != null) {
                    sidewalkCells.add(cell);
                    sidewalkSources.put(cell, classification.sidewalkRoad);
                } else {
                    // Old templates without semantic metadata remain buildable as roads.
                    surfaceCells.add(cell);
                }
            }

            // P5: curb cells are the sidewalk-side boundary adjacent to the new carriageway.
            Set<BlockPos> roadwayCells = new HashSet<>(surfaceCells);
            roadwayCells.addAll(bicycleLaneCells);
            Set<BlockPos> curbCells = new HashSet<>();
            for (BlockPos sidewalk : sidewalkCells) {
                // Keep a one-cell-wide corner sidewalk intact. A curb is a separate edge
                // band only when there is actual sidewalk space behind it; otherwise the
                // old rule converted every corner tile into curb and made a hard white box.
                if (hasSurfaceNeighbour(sidewalk, roadwayCells)
                        && hasSidewalkNeighbour(sidewalk, sidewalkCells)) {
                    curbCells.add(sidewalk);
                }
            }

            int maxAboveSurface = participants.stream()
                    .mapToInt(road -> Math.max(0, road.maxBlockYOffset() - road.surfaceYOffset()))
                    .max().orElse(0);

            for (BlockPos surfacePos : plan.cells()) {
                if (!canWrite(level, surfacePos)) continue;
                // Remove old template markings/decoration above the baseline before replacing
                // the junction floor. The semantic sidewalk/curb elevations are restored below.
                for (int dy = 1; dy <= maxAboveSurface; dy++) {
                    BlockPos upper = surfacePos.above(dy);
                    if (canWrite(level, upper) && !level.getBlockState(upper).isAir()) {
                        if (level.setBlock(upper, AIR, 3)) changed++;
                    }
                }
            }

            for (BlockPos cell : surfaceCells) {
                if (canWrite(level, cell) && !level.getBlockState(cell).equals(unifiedSurface)) {
                    if (level.setBlock(cell, unifiedSurface, 3)) changed++;
                }
            }
            for (BlockPos cell : bicycleLaneCells) {
                RoadSegment source = bicycleLaneSources.get(cell);
                if (source == null) continue;
                BlockState bicycleLane = RoadMaterialResolver.state(source, RoadBlockRole.BICYCLE_LANE,
                        unifiedSurface);
                BlockPos target = rolePosition(cell, source, testers.get(source.id()), RoadBlockRole.BICYCLE_LANE);
                if (canWrite(level, target) && !level.getBlockState(target).equals(bicycleLane)) {
                    if (level.setBlock(target, bicycleLane, 3)) changed++;
                }
            }
            for (BlockPos cell : sidewalkCells) {
                RoadSegment source = sidewalkSources.get(cell);
                if (source == null) continue;
                BlockState sidewalk = RoadMaterialResolver.state(source, RoadBlockRole.SIDEWALK, DEFAULT_SIDEWALK);
                BlockPos target = rolePosition(cell, source, testers.get(source.id()), RoadBlockRole.SIDEWALK);
                if (canWrite(level, target) && !level.getBlockState(target).equals(sidewalk)) {
                    if (level.setBlock(target, sidewalk, 3)) changed++;
                }
            }
            for (BlockPos cell : curbCells) {
                RoadSegment source = sidewalkSources.get(cell);
                if (source == null) continue;
                BlockState curb = RoadMaterialResolver.state(source, RoadBlockRole.CURB,
                        RoadMaterialResolver.state(source, RoadBlockRole.SIDEWALK, DEFAULT_SIDEWALK));
                BlockPos target = rolePosition(cell, source, testers.get(source.id()), RoadBlockRole.CURB);
                if (canWrite(level, target) && !level.getBlockState(target).equals(curb)) {
                    if (level.setBlock(target, curb, 3)) changed++;
                }
            }

            // P6: clear old lane markings from the full crosswalk/stop-line approach corridor,
            // including continuous road pieces built in separate operations. Then paint
            // longitudinal three-block zebra stripes and a stop line over the driver's right half.
            JunctionMarkingGenerator.Generated generated = JunctionMarkingGenerator.generate(plan, byId);
            for (Map.Entry<UUID, Set<BlockPos>> clearEntry : generated.erasePositions().entrySet()) {
                RoadSegment source = byId.get(clearEntry.getKey());
                if (source == null) continue;
                for (BlockPos pos : clearEntry.getValue()) {
                    if (!canWrite(level, pos)) continue;
                    BlockState current = level.getBlockState(pos);
                    // The erase mask covers the full non-sidewalk roadway corridor. Only
                    // states assigned ROAD_MARKING are changed, even if a material is shared
                    // by more than one role. Surface-level markings are restored to pavement;
                    // elevated marking layers become air. This also removes stale zebra blocks
                    // left by older generator versions.
                    if (RoadMaterialResolver.isRoleBlock(source, current, RoadBlockRole.ROAD_MARKING)) {
                        BlockState replacement = underlyingRoadState(source, pos);
                        if (!current.equals(replacement) && level.setBlock(pos, replacement, 3)) changed++;
                    }
                }
            }
            for (Map.Entry<BlockPos, BlockState> entry : generated.blocks().entrySet()) {
                BlockPos pos = entry.getKey();
                if (canWrite(level, pos) && !level.getBlockState(pos).equals(entry.getValue())) {
                    if (level.setBlock(pos, entry.getValue(), 3)) changed++;
                }
            }
        }
        return changed;
    }


    private static BlockState underlyingRoadState(RoadSegment road, BlockPos pos) {
        int baseY = pos.getY() - road.markingYOffset();
        int surfaceY = baseY + road.surfaceYOffset();
        int bicycleY = baseY + road.bicycleLaneYOffset();
        JunctionRasterizer.RoadBandTester tester = JunctionRasterizer.tester(road);
        boolean bicycleBand = tester != null && tester.blockIntersectsBicycleLane(pos);
        if (pos.getY() == bicycleY && bicycleBand) {
            return RoadMaterialResolver.state(road, RoadBlockRole.BICYCLE_LANE,
                    RoadMaterialResolver.state(road, RoadBlockRole.ROAD_SURFACE, DEFAULT_SURFACE));
        }
        if (pos.getY() == surfaceY) {
            return RoadMaterialResolver.state(road, RoadBlockRole.ROAD_SURFACE, DEFAULT_SURFACE);
        }
        // Marking blocks on a layer above/below the surface are decorations, not pavement.
        return AIR;
    }

    private static CellClassification classify(BlockPos cell, List<RoadSegment> roads,
                                               Map<UUID, JunctionRasterizer.RoadBandTester> testers) {
        boolean carriageway = false;
        RoadSegment bestBicycleLane = null;
        double bestBicycleDistance = Double.POSITIVE_INFINITY;
        RoadSegment bestSidewalk = null;
        double bestSidewalkDistance = Double.POSITIVE_INFINITY;
        List<SidewalkHit> sidewalkHits = new java.util.ArrayList<>();
        double x = cell.getX() + 0.5;
        double z = cell.getZ() + 0.5;

        for (RoadSegment road : roads) {
            JunctionRasterizer.RoadBandTester tester = testers.get(road.id());
            if (tester == null) continue;
            if (tester.blockIntersectsCarriageway(cell)) {
                carriageway = true;
                continue;
            }
            if (tester.blockIntersectsBicycleLane(cell)) {
                JunctionRasterizer.RoadLateral hit = tester.locate(x, z);
                if (hit != null && hit.distanceSquared() < bestBicycleDistance) {
                    bestBicycleDistance = hit.distanceSquared();
                    bestBicycleLane = road;
                }
                continue;
            }
            if (tester.blockIntersectsSidewalk(cell)) {
                JunctionRasterizer.RoadLateral hit = tester.locate(x, z);
                if (hit == null) continue;
                double score = hit.distanceSquared();
                if (score < bestSidewalkDistance) {
                    bestSidewalkDistance = score;
                    bestSidewalk = road;
                }
                double depth = sidewalkDepth(road, hit.lateral());
                double width = sidewalkWidthAt(road, hit.lateral());
                if (width > 0.0) sidewalkHits.add(new SidewalkHit(road, depth, width));
            }
        }

        // Motor/bicycle roadway takes precedence over any overlapping sidewalk band.
        if (!carriageway && bestBicycleLane == null && sidewalkHits.size() >= 2) {
            for (int i = 0; i < sidewalkHits.size() && bestBicycleLane == null; i++) {
                for (int j = i + 1; j < sidewalkHits.size(); j++) {
                    SidewalkHit a = sidewalkHits.get(i);
                    SidewalkHit b = sidewalkHits.get(j);
                    if (a.road.id().equals(b.road.id())) continue;
                    double bevelRadius = 0.5 * Math.min(a.width, b.width);
                    if (Math.hypot(a.depth, b.depth) < bevelRadius - 1.0E-7) {
                        carriageway = true;
                        bestSidewalk = null;
                        break;
                    }
                }
            }
        }
        return new CellClassification(carriageway, bestBicycleLane, bestSidewalk);
    }

    /** Use the source road's actual interpolated centreline height for role layers. */
    private static BlockPos rolePosition(BlockPos cell, RoadSegment source,
                                         JunctionRasterizer.RoadBandTester tester, RoadBlockRole role) {
        JunctionRasterizer.RoadLateral hit = tester == null ? null
                : tester.locate(cell.getX() + 0.5, cell.getZ() + 0.5);
        int centerY = hit == null
                ? cell.getY() - source.surfaceYOffset()
                : (int) Math.floor(hit.centerY());
        return new BlockPos(cell.getX(), centerY + RoadMaterialResolver.yOffset(source, role), cell.getZ());
    }

    private static double sidewalkDepth(RoadSegment road, double lateral) {
        double min = JunctionRasterizer.roadwayMin(road);
        double max = JunctionRasterizer.roadwayMax(road);
        return lateral < min ? min - lateral : lateral > max ? lateral - max : 0.0;
    }

    private static double sidewalkWidthAt(RoadSegment road, double lateral) {
        double min = JunctionRasterizer.roadwayMin(road);
        double max = JunctionRasterizer.roadwayMax(road);
        return lateral < min
                ? Math.max(0.0, min + road.width() / 2.0)
                : Math.max(0.0, road.width() / 2.0 - max);
    }

    private static boolean hasSurfaceNeighbour(BlockPos pos, Set<BlockPos> surface) {
        return surface.contains(pos.north()) || surface.contains(pos.south())
                || surface.contains(pos.east()) || surface.contains(pos.west());
    }

    private static boolean hasSidewalkNeighbour(BlockPos pos, Set<BlockPos> sidewalks) {
        return sidewalks.contains(pos.north()) || sidewalks.contains(pos.south())
                || sidewalks.contains(pos.east()) || sidewalks.contains(pos.west());
    }

    private static boolean canWrite(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos);
    }

    private record CellClassification(boolean carriageway, RoadSegment bicycleLaneRoad,
                                      RoadSegment sidewalkRoad) { }
    private record SidewalkHit(RoadSegment road, double depth, double width) { }
}
