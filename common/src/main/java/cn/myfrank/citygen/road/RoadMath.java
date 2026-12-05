package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 两个节点之间的道路中心线。
 *
 * <p>角度采用与 MTR / StationBuilder {@link VanillaCurveData.Angle} 相同的约定：
 * 0° = 东（+X），90° = 南（+Z），以 22.5° 为一档。计算形状时直接复用
 * {@link VanillaCurveData#getAngles} + QUADRATIC，和 StationBuilder 里 MTR 轨道
 * 的 {@code Rail.getAngles} 方法是同一套逻辑。</p>
 */
public final class RoadMath {
    private static final double EPS = 0.01;
    /** 方向档位：22.5°。 */
    public static final float ANGLE_STEP = 22.5f;

    private RoadMath() {
    }

    /**
     * 把玩家朝向（Minecraft yaw，0=南、90=西）转换成轨道/道路角度（0=东、90=南），
     * 并按 22.5° 吸附。
     */
    public static float playerYawToAngle(float yaw) {
        double radians = Math.toRadians(yaw);
        double x = -Math.sin(radians);
        double z = Math.cos(radians);
        if (Math.abs(x) < 1.0E-6 && Math.abs(z) < 1.0E-6) {
            return 0.0f;
        }
        return snapAngle((float) Math.toDegrees(Math.atan2(z, x)));
    }

    /** 把角度吸附到 22.5° 的整数倍。 */
    public static float snapAngle(float angle) {
        return Math.round(angle / ANGLE_STEP) * ANGLE_STEP;
    }

    /**
     * 根据起点/终点的位置与方向构造中心线。
     *
     * @param startAngle 起点方向，0=东、90=南，22.5° 档位
     * @param endAngle   终点方向，同一约定
     */
    public static CurveData createCurve(BlockPos start, float startAngle, BlockPos end, float endAngle) {
        if (start.equals(end)) {
            return new LineCurve(start, end);
        }
        // getAngles 会像 MTR 的 Rail.getAngles 一样，根据两端连线方向自动做 180° 翻转
        var angles = VanillaCurveData.getAngles(
                start, snapAngle(startAngle), end, snapAngle(endAngle));
        VanillaCurveData curve = new VanillaCurveData(
                start, angles.left(), end, angles.right(), VanillaCurveData.Shape.QUADRATIC, 0.0);
        if (!curve.isValid() || curve.getLength() < 0.5) {
            return new LineCurve(start, end);
        }
        return curve;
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
     * 以较小的固定弧长间距保存高精度曲线点，供路口任意角度几何计算使用。
     * 不使用 BlockPos，避免浅角度道路被整数取整成长距离的水平/竖直台阶。
     */
    public static java.util.List<RoadPoint> samplePrecisePath(CurveData curve) {
        java.util.List<RoadPoint> points = new java.util.ArrayList<>();
        double length = Math.max(0.0, curve.getLength());
        int steps = Math.max(1, (int) Math.ceil(length / 0.25));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = curve.getPosition(length * i / steps);
            points.add(new RoadPoint(point.x, point.y, point.z));
        }
        return points;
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
