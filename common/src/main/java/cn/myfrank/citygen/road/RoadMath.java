package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 两个节点之间的道路中心线。
 *
 * <p>有水平位移时复用 StationBuilder 的 {@link VanillaCurveData}（QUADRATIC 形状），
 * 退化情况（同一点 / 纯竖直）使用直线。</p>
 */
public final class RoadMath {
    private static final double EPS = 0.01;

    private RoadMath() {
    }

    /**
     * 根据起点/终点的位置与朝向构造中心线。
     *
     * @param startYaw 起点处玩家朝向（Minecraft yaw，0 = 南）
     * @param endYaw   终点处玩家朝向
     */
    public static CurveData createCurve(BlockPos start, float startYaw, BlockPos end, float endYaw) {
        if (start.equals(end)) {
            return new LineCurve(start, end);
        }
        var angles = VanillaCurveData.getAngles(start, snapYaw(startYaw), end, snapYaw(endYaw));
        VanillaCurveData curve = new VanillaCurveData(
                start, angles.left(), end, angles.right(), VanillaCurveData.Shape.QUADRATIC, 0.0);
        if (!curve.isValid() || curve.getLength() < 0.5) {
            return new LineCurve(start, end);
        }
        return curve;
    }

    /** 将玩家朝向吸附到 45° 的整数倍，避免生成过于细碎的曲线。 */
    public static float snapYaw(float yaw) {
        return Math.round(yaw / 45.0f) * 45.0f;
    }

    /** 曲线在弧长 {@code s} 处的单位切向量（只保留水平方向）。 */
    public static Vec3 tangent(CurveData curve, double s) {
        double length = curve.getLength();
        double from = Math.max(0.0, Math.min(length, s) - EPS);
        double to = Math.min(length, Math.max(0.0, s) + EPS);
        Vec3 a = curve.getPosition(from);
        Vec3 b = curve.getPosition(to);
        Vec3 direction = new Vec3(b.x - a.x, 0.0, b.z - a.z);
        if (direction.lengthSqr() < 1.0E-8) {
            Vec3 fallback = curve.getPosition(Math.min(length, s + 1.0)).subtract(curve.getPosition(s));
            direction = new Vec3(fallback.x, 0.0, fallback.z);
        }
        return direction.lengthSqr() < 1.0E-8 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
    }

    /**
     * 以 1 格为间隔采样中心线，并把结果转换成整数方块坐标。
     *
     * <p>这些点会写进存档，供以后计算交叉口使用。</p>
     */
    public static java.util.List<BlockPos> samplePath(CurveData curve) {
        java.util.List<BlockPos> path = new java.util.ArrayList<>();
        double length = Math.max(1.0, curve.getLength());
        int steps = Math.max(1, (int) Math.ceil(length));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = curve.getPosition(length * i / steps);
            BlockPos pos = new BlockPos(
                    (int) Math.floor(point.x),
                    (int) Math.floor(point.y),
                    (int) Math.floor(point.z));
            if (path.isEmpty() || !path.get(path.size() - 1).equals(pos)) {
                path.add(pos);
            }
        }
        return path;
    }
}
