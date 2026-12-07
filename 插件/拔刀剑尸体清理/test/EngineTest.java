import com.sbclean.*;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Arrays;

/** 离线单测：不需要启动服务器，直接验证判定/持久化逻辑。 */
public final class EngineTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        testDefaults();
        testDeathDropFlow();
        testPlacedStandsAreSafe();
        testCleanAllMode();
        testNoBlade();
        testNoDropMode();
        testPersistenceSurvivesRestart();
        testAdopt();
        testDeathWindowExpires();
        testWorldFilterAndPatterns();
        testIndependentStands();

        System.out.println();
        System.out.println("通过 " + passed + " 项，失败 " + failed + " 项");
        if (failed > 0) {
            System.exit(1);
        }
    }

    /* ------------------------------------------------------------------ */

    private static MemoryConfiguration cfg() {
        MemoryConfiguration c = new MemoryConfiguration();
        c.set("check-interval-ticks", 100);
        c.set("max-remove-per-check", 30);
        c.set("remove-after-seconds", 900);
        c.set("only-death-drops", true);
        c.set("drop-blade", true);
        c.set("force-remove-without-drop", false);
        c.set("dropped-blade-despawn-seconds", 0);
        c.set("death-match-seconds", 15);
        c.set("death-match-radius", 4.0);
        c.set("notify-radius", 8.0);
        c.set("notify-message", "&7test");
        c.set("entity-classes", Arrays.asList("mods.flammpfeil.slashblade.entity.EntityBladeStand"));
        c.set("debug", true);
        return c;
    }

    private static File tmpStore() throws Exception {
        File f = File.createTempFile("stands", ".dat");
        f.delete();
        return f;
    }

    private static void testDefaults() {
        CleanerConfig c = CleanerConfig.from(new MemoryConfiguration());
        check("默认间隔 100 tick", c.checkIntervalTicks == 100);
        check("默认寿命 900 秒", c.removeAfterSeconds == 900L);
        check("默认只清死亡尸体", c.onlyDeathDrops);
        check("默认掉刀", c.dropBlade);
        check("默认目标类", c.matches("mods.flammpfeil.slashblade.entity.EntityBladeStand"));
        check("默认不匹配别的实体", !c.matches("net.minecraft.entity.item.EntityItem"));
        check("全部世界默认开启", c.isWorldEnabled("world") && c.isWorldEnabled("spawn"));
    }

    private static StandInfo stand(String key, double x, double y, double z, boolean blade) {
        return new StandInfo(key, "mods.flammpfeil.slashblade.entity.EntityBladeStand",
                "world", x, y, z, 100, blade);
    }

    private static void testDeathDropFlow() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        DeathTracker deaths = new DeathTracker();
        CleanerEngine engine = new CleanerEngine(c, store, deaths);

        long t0 = 1_000_000L;
        deaths.add("world", 10, 64, 10, t0);
        StandInfo s = stand("u1", 10.5, 64, 10.5, true);

        check("死亡点附近的尸体 -> 保留（还没到期）", engine.decide(s, t0) == CleanerEngine.Action.KEEP);
        check("分类为死亡尸体", store.get("u1").kind == StandKind.DEATH_DROP);

        long almost = t0 + 899_000L;
        check("899 秒时仍保留", engine.decide(s, almost) == CleanerEngine.Action.KEEP);

        long due = t0 + 900_000L;
        check("900 秒到期 -> 掉刀并删除", engine.decide(s, due) == CleanerEngine.Action.EJECT_AND_REMOVE);
    }

    private static void testPlacedStandsAreSafe() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        CleanerEngine engine = new CleanerEngine(c, store, new DeathTracker());
        StandInfo s = stand("p1", 0, 64, 0, true); // 附近没有死亡
        long t0 = 1_000_000L;
        check("玩家摆的刀挂台 -> 保留", engine.decide(s, t0) == CleanerEngine.Action.KEEP);
        check("分类为其它", store.get("p1").kind == StandKind.PLACED);
        check("一年后也不动", engine.decide(s, t0 + 365L * 24L * 3600L * 1000L) == CleanerEngine.Action.KEEP);
    }

    private static void testCleanAllMode() throws Exception {
        MemoryConfiguration mc = cfg();
        mc.set("only-death-drops", false);
        CleanerConfig c = CleanerConfig.from(mc);
        StandStore store = new StandStore(tmpStore());
        CleanerEngine engine = new CleanerEngine(c, store, new DeathTracker());
        StandInfo s = stand("p2", 0, 64, 0, true);
        long t0 = 1_000_000L;
        engine.decide(s, t0);
        check("全清模式下摆的也到期删除", engine.decide(s, t0 + 900_000L) == CleanerEngine.Action.EJECT_AND_REMOVE);
    }

    private static void testNoBlade() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        DeathTracker deaths = new DeathTracker();
        CleanerEngine engine = new CleanerEngine(c, store, deaths);
        long t0 = 1_000_000L;
        deaths.add("world", 3, 64, 3, t0);
        StandInfo s = stand("e1", 3, 64, 3, false);
        engine.decide(s, t0);
        check("空尸体 -> 直接删除", engine.decide(s, t0 + 900_000L) == CleanerEngine.Action.REMOVE);
    }

    private static void testNoDropMode() throws Exception {
        MemoryConfiguration mc = cfg();
        mc.set("drop-blade", false);
        CleanerConfig c = CleanerConfig.from(mc);
        StandStore store = new StandStore(tmpStore());
        DeathTracker deaths = new DeathTracker();
        CleanerEngine engine = new CleanerEngine(c, store, deaths);
        long t0 = 1_000_000L;
        deaths.add("world", 3, 60, 3, t0);
        StandInfo s = stand("d1", 3, 60, 3, true);
        engine.decide(s, t0);
        check("关闭掉刀 -> 直接删除", engine.decide(s, t0 + 900_000L) == CleanerEngine.Action.REMOVE);
    }

    private static void testPersistenceSurvivesRestart() throws Exception {
        File file = tmpStore();
        CleanerConfig c = CleanerConfig.from(cfg());
        long t0 = 5_000_000L;

        StandStore s1 = new StandStore(file);
        CleanerEngine e1 = new CleanerEngine(c, s1, new DeathTracker());
        e1.classify(stand("r1", 0, 70, 0, true), t0);
        s1.save();
        check("stands.dat 已写出", file.isFile());

        StandStore s2 = new StandStore(file);
        s2.load();
        CleanerEngine e2 = new CleanerEngine(c, s2, new DeathTracker());
        check("重启后记录仍在", s2.get("r1") != null);
        check("重启后首次时间不变", s2.get("r1").firstSeen == t0);
        s2.get("r1").kind = StandKind.DEATH_DROP;
        check("重启后年龄继续累加", e2.decide(stand("r1", 0, 70, 0, true), t0 + 900_000L)
                == CleanerEngine.Action.EJECT_AND_REMOVE);
    }

    private static void testAdopt() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        CleanerEngine engine = new CleanerEngine(c, store, new DeathTracker());
        long t0 = 1_000_000L;
        StandInfo s = stand("a1", 0, 64, 0, true);
        check("未登记时保留", engine.decide(s, t0) == CleanerEngine.Action.KEEP);
        engine.adopt(s, t0);
        check("adopt 后变成死亡尸体", store.get("a1").kind == StandKind.DEATH_DROP);
        check("adopt 后到期会被清理", engine.decide(s, t0 + 900_000L) == CleanerEngine.Action.EJECT_AND_REMOVE);
    }

    private static void testDeathWindowExpires() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        DeathTracker deaths = new DeathTracker();
        CleanerEngine engine = new CleanerEngine(c, store, deaths);
        long t0 = 1_000_000L;
        deaths.add("world", 5, 64, 5, t0);
        // 死亡 60 秒后（窗口只有 15 秒）才出现的尸体，不能算死亡尸体
        StandInfo s = stand("w1", 5, 64, 5, true);
        engine.decide(s, t0 + 60_000L);
        check("超出时间窗不算死亡尸体", store.get("w1").kind == StandKind.PLACED);

        // 距离超出 4 格也不算
        StandInfo far = stand("w2", 20, 64, 20, true);
        deaths.add("world", 0, 64, 0, t0 + 100_000L);
        engine.decide(far, t0 + 100_500L);
        check("超出半径不算死亡尸体", store.get("w2").kind == StandKind.PLACED);

        // 其它世界不算
        StandInfo other = new StandInfo("w3", "mods.flammpfeil.slashblade.entity.EntityBladeStand",
                "world_nether", 0, 64, 0, 10, true);
        engine.decide(other, t0 + 100_500L);
        check("跨世界不算死亡尸体", store.get("w3").kind == StandKind.PLACED);
    }

    private static void testWorldFilterAndPatterns() {
        MemoryConfiguration mc = cfg();
        mc.set("worlds", Arrays.asList("world"));
        mc.set("world-blacklist", Arrays.asList("world_nether"));
        mc.set("entity-classes", Arrays.asList("mods.flammpfeil.slashblade.entity.*",
                "net.minecraft.entity.item.EntityArmorStand"));
        CleanerConfig c = CleanerConfig.from(mc);
        check("白名单内的世界", c.isWorldEnabled("world"));
        check("白名单外的世界被排除", !c.isWorldEnabled("world_the_end"));
        check("黑名单优先", !c.isWorldEnabled("world_nether"));
        check("通配符全名", c.matches("mods.flammpfeil.slashblade.entity.EntityBladeStand"));
        check("通配符不解其它模组", !c.matches("mods.other.entity.EntityBladeStand"));
        check("精确类名", c.matches("net.minecraft.entity.item.EntityArmorStand"));
        check("简名也能匹配", c.matches("EntityArmorStand"));
    }

    private static void testIndependentStands() throws Exception {
        CleanerConfig c = CleanerConfig.from(cfg());
        StandStore store = new StandStore(tmpStore());
        DeathTracker deaths = new DeathTracker();
        CleanerEngine engine = new CleanerEngine(c, store, deaths);
        long t0 = 1_000_000L;
        deaths.add("world", 100, 64, 100, t0);
        StandInfo a = stand("i1", 100, 64, 100, true);
        StandInfo b = stand("i2", 500, 64, 500, true);
        engine.decide(a, t0);
        engine.decide(b, t0);
        check("两具尸体分类不同", store.get("i1").kind == StandKind.DEATH_DROP
                && store.get("i2").kind == StandKind.PLACED);
        check("只有死亡尸体到期被清", engine.decide(a, t0 + 1_000_000L) != CleanerEngine.Action.KEEP
                && engine.decide(b, t0 + 1_000_000L) == CleanerEngine.Action.KEEP);
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  [OK]   " + name);
        } else {
            failed++;
            System.out.println("  [FAIL] " + name);
        }
    }
}
