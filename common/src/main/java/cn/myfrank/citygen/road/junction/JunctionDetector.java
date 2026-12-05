package cn.myfrank.citygen.road.junction;

import cn.myfrank.citygen.road.RoadSegment;
import java.util.ArrayList;
import java.util.List;

/** P2：检测道路之间的连续几何交集，不执行 Minecraft 方块栅格化。 */
public final class JunctionDetector {
    private JunctionDetector() { }

    public static List<JunctionGeometry> detectNewRoad(List<RoadSegment> existingRoads, RoadSegment newRoad) {
        if (existingRoads == null || newRoad == null || newRoad.geometryPath().isEmpty()) return List.of();
        List<JunctionGeometry> intersections = new ArrayList<>();
        for (RoadSegment existing : existingRoads) {
            if (existing == null || existing.id().equals(newRoad.id()) || existing.geometryPath().isEmpty()) continue;
            if (JunctionRasterizer.hasIntersection(existing, newRoad)) {
                intersections.add(new JunctionGeometry(existing, newRoad));
            }
        }
        return List.copyOf(intersections);
    }
}
