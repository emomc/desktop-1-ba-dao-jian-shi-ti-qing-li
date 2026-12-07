package com.sbclean;

/** 判定核心：给一具尸体下结论。纯逻辑，无 Bukkit 依赖，可离线单测。 */
public final class CleanerEngine {

    public enum Action {
        /** 保留。 */
        KEEP,
        /** 直接删除。 */
        REMOVE,
        /** 先把刀掉落出来，再删除。 */
        EJECT_AND_REMOVE
    }

    private final CleanerConfig cfg;
    private final StandStore store;
    private final DeathTracker deaths;

    public CleanerEngine(CleanerConfig cfg, StandStore store, DeathTracker deaths) {
        this.cfg = cfg;
        this.store = store;
        this.deaths = deaths;
    }

    public CleanerConfig config() {
        return cfg;
    }

    public StandStore store() {
        return store;
    }

    /**
     * 首次登记：死亡点附近的尸体判定为 DEATH_DROP，其它判定为 PLACED。
     * 由扫描与 EntitySpawnEvent 两处共同调用，先到先登记。
     */
    public StandStore.Record classify(StandInfo info, long now) {
        StandStore.Record rec = store.get(info.key);
        if (rec != null) {
            return rec;
        }
        boolean death = deaths.near(info.worldName, info.x, info.y, info.z,
                now, cfg.deathMatchMillis, cfg.deathMatchRadius);
        return store.register(info.key, death ? StandKind.DEATH_DROP : StandKind.PLACED, now);
    }

    /** 让一具已存在的尸体被当作死亡尸体处理（/sbclean adopt 用）。 */
    public void adopt(StandInfo info, long now) {
        store.adopt(info.key, now);
    }

    public Action decide(StandInfo info, long now) {
        StandStore.Record rec = classify(info, now);
        store.touch(rec, now);

        if (rec.kind == StandKind.PLACED && cfg.onlyDeathDrops) {
            return Action.KEEP;
        }
        if ((now - rec.firstSeen) / 1000L < cfg.removeAfterSeconds) {
            return Action.KEEP;
        }
        if (cfg.dropBlade && info.hasBlade) {
            return Action.EJECT_AND_REMOVE;
        }
        return Action.REMOVE;
    }
}
