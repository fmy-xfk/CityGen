package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * 沿中心线平铺道路模板。
 *
 * <p>把曲线按模板长度切块，每块以切线方向旋转模板的本地坐标，再按“前进 / 横向”两个轴
 * 展开成世界坐标。方块状态本身按最接近的 90° 旋转处理（原版 {@link Rotation} 只支持 90° 的整数倍），
 * 因此方块位置能严格贴合任意角度的曲线，而楼梯、墙等有朝向的方块以 90° 为粒度近似。</p>
 */
public final class RoadBuilder {
    private static final double SIDE_EPS = 1.0E-6;

    private RoadBuilder() {
    }

    public record Result(RoadSegment segment, int tiles, int blocks) {
    }

    public static Result build(
            ServerLevel level,
            RoadTemplate template,
            BlockPos start,
            float startYaw,
            BlockPos end,
            float endYaw
    ) {
        CurveData curve = RoadMath.createCurve(start, startYaw, end, endYaw);
        double totalLength = Math.max(1.0, curve.getLength());
        int tileLength = Math.max(1, template.length());
        int tiles = Math.max(1, (int) Math.ceil(totalLength / tileLength));
        double spacing = totalLength / tiles;

        List<RoadTemplate.LocalBlock> blocks = template.blocks();
        int placed = 0;
        for (int i = 0; i < tiles; i++) {
            // 第一段模板从起点开始，向后依次平铺；spacing 略小于模板长度时允许少量重叠
            double tileStart = i * spacing;
            double mid = Math.min(totalLength, tileStart + tileLength / 2.0);
            Vec3 center = curve.getPosition(mid);
            Vec3 forward = RoadMath.tangent(curve, mid);
            placed += placeTile(level, template, blocks, center, forward);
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
                path);
        RoadNetworkData.get(level).addRoad(segment);
        return new Result(segment, tiles, placed);
    }

    private static int placeTile(
            ServerLevel level,
            RoadTemplate template,
            List<RoadTemplate.LocalBlock> blocks,
            Vec3 center,
            Vec3 tangent
    ) {
        Vec3 forward = new Vec3(tangent.x, 0.0, tangent.z);
        if (forward.lengthSqr() < SIDE_EPS) {
            forward = new Vec3(0.0, 0.0, 1.0);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);

        boolean alongX = template.axis() == Direction.Axis.X;
        double halfForward = (template.length() - 1) / 2.0;
        double halfSide = (template.width() - 1) / 2.0;
        int baseY = (int) Math.floor(center.y + SIDE_EPS);

        Direction localForward = alongX ? Direction.EAST : Direction.SOUTH;
        Direction worldForward = horizontalDirection(forward);
        Rotation rotation = rotationFor(localForward, worldForward);

        int placed = 0;
        for (RoadTemplate.LocalBlock block : blocks) {
            double forwardOffset = (alongX ? block.x() : block.z()) - halfForward;
            double sideOffset = (alongX ? block.z() : block.x()) - halfSide;

            int x = (int) Math.round(center.x + forward.x * forwardOffset + right.x * sideOffset);
            int z = (int) Math.round(center.z + forward.z * forwardOffset + right.z * sideOffset);
            BlockPos pos = new BlockPos(x, baseY + block.y(), z);
            if (!level.isInWorldBounds(pos)) {
                continue;
            }
            BlockState state = block.state().rotate(rotation);
            if (level.setBlock(pos, state, Block.UPDATE_ALL)) {
                placed++;
            }
        }
        return placed;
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
