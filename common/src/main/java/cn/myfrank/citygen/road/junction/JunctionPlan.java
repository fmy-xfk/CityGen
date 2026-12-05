package cn.myfrank.citygen.road.junction;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Rasterized junction footprint plus road approaches used for sidewalk and marking generation. */
public record JunctionPlan(
        Set<UUID> roadIds,
        List<BlockPos> cells,
        List<JunctionApproach> approaches
) {
    public JunctionPlan {
        roadIds = roadIds == null ? Set.of() : Set.copyOf(roadIds);
        cells = cells == null ? List.of() : List.copyOf(cells);
        approaches = approaches == null ? List.of() : List.copyOf(approaches);
    }

    /** Compatibility constructor for saved/test code from P1-P3. */
    public JunctionPlan(Set<UUID> roadIds, List<BlockPos> cells) {
        this(roadIds, cells, List.of());
    }

    public int minX() { return cells.stream().mapToInt(BlockPos::getX).min().orElse(0); }
    public int maxX() { return cells.stream().mapToInt(BlockPos::getX).max().orElse(0); }
    public int minZ() { return cells.stream().mapToInt(BlockPos::getZ).min().orElse(0); }
    public int maxZ() { return cells.stream().mapToInt(BlockPos::getZ).max().orElse(0); }
}
