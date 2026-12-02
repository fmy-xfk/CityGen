package cn.myfrank.citygen.road;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** 两个方块之间的直线中心线，仅在曲线退化时使用。 */
public final class LineCurve implements CurveData {
    private final Vec3 start;
    private final Vec3 end;
    private final double length;

    public LineCurve(BlockPos start, BlockPos end) {
        this.start = new Vec3(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
        this.end = new Vec3(end.getX() + 0.5, end.getY(), end.getZ() + 0.5);
        this.length = Math.max(1.0, Math.hypot(end.getX() - start.getX(), end.getZ() - start.getZ()));
    }

    @Override
    public double getLength() {
        return length;
    }

    @Override
    public Vec3 getPosition(double s) {
        double t = Math.max(0.0, Math.min(1.0, s / length));
        return new Vec3(
                start.x + (end.x - start.x) * t,
                start.y + (end.y - start.y) * t,
                start.z + (end.z - start.z) * t);
    }
}
