package com.sbclean;

import java.util.ArrayDeque;
import java.util.Iterator;

/** 最近一段时间的死亡点缓存，用来判断“尸体”是不是死亡掉落产生的。 */
public final class DeathTracker {

    private static final int MAX_ENTRIES = 512;

    private final ArrayDeque<Death> deaths = new ArrayDeque<Death>();

    public void add(String world, double x, double y, double z, long now) {
        if (world == null) {
            return;
        }
        deaths.addLast(new Death(world, x, y, z, now));
        while (deaths.size() > MAX_ENTRIES) {
            deaths.removeFirst();
        }
    }

    public boolean near(String world, double x, double y, double z,
                        long now, long windowMillis, double radius) {
        if (world == null) {
            return false;
        }
        double radiusSq = radius * radius;
        for (Death d : deaths) {
            if (now - d.time > windowMillis) {
                continue;
            }
            if (!d.world.equals(world)) {
                continue;
            }
            double dx = d.x - x;
            double dy = d.y - y;
            double dz = d.z - z;
            if (dx * dx + dy * dy + dz * dz <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    public void prune(long now, long windowMillis) {
        Iterator<Death> it = deaths.iterator();
        while (it.hasNext()) {
            if (now - it.next().time > windowMillis) {
                it.remove();
            }
        }
    }

    public int size() {
        return deaths.size();
    }

    private static final class Death {
        final String world;
        final double x;
        final double y;
        final double z;
        final long time;

        Death(String world, double x, double y, double z, long time) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }
}
