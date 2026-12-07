package com.sbclean;

/** 一个尸体的纯数据快照，便于在不依赖服务端的情况下测试判定逻辑。 */
public final class StandInfo {

    public final String key;
    public final String className;
    public final String worldName;
    public final double x;
    public final double y;
    public final double z;
    public final int ticksLived;
    public final boolean hasBlade;

    public StandInfo(String key, String className, String worldName,
                     double x, double y, double z, int ticksLived, boolean hasBlade) {
        this.key = key;
        this.className = className;
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.ticksLived = ticksLived;
        this.hasBlade = hasBlade;
    }

    public double distanceSq(double ox, double oy, double oz) {
        double dx = x - ox;
        double dy = y - oy;
        double dz = z - oz;
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    public String toString() {
        return className + "@" + worldName + "(" + round(x) + "," + round(y) + "," + round(z) + ")";
    }

    private static String round(double v) {
        return String.valueOf(Math.round(v * 10.0D) / 10.0D);
    }
}
