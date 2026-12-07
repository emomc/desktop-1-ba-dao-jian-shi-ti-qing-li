package com.sbclean;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 拔刀剑尸体自动清理。
 * <p>SlashBlade 在玩家/怪物死亡时会把掉落的刀变成一个刀挂台实体（EntityBladeStand），
 * 这些“尸体”没有寿命、永远不会自己消失，服务器跑久了就会到处堆积。
 * 本插件按“首次出现时间”统计寿命，超时后把刀掉落在地上再删除尸体。</p>
 */
public final class SlashBladeCleanerPlugin extends JavaPlugin {

    public static final String PREFIX = ChatColor.DARK_GRAY + "[" + ChatColor.AQUA + "拔刀剑"
            + ChatColor.DARK_GRAY + "] " + ChatColor.RESET;

    private static final long SAVE_INTERVAL_MILLIS = 60_000L;
    private static final long RECORD_IDLE_MILLIS = 7L * 24L * 60L * 60L * 1000L;

    private CleanerConfig cfg;
    private StandStore store;
    private DeathTracker deaths;
    private CleanerEngine engine;

    private BukkitTask task;
    private long lastSave;
    private String lastScan = "尚未扫描";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        cfg = CleanerConfig.from(getConfig());
        store = new StandStore(new File(getDataFolder(), "stands.dat"));
        store.load();
        deaths = new DeathTracker();
        engine = new CleanerEngine(cfg, store, deaths);

        getServer().getPluginManager().registerEvents(new DeathListener(this), this);

        PluginCommand cmd = getCommand("sbclean");
        if (cmd != null) {
            SbCleanCommand executor = new SbCleanCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        scheduleTask();
        lastSave = System.currentTimeMillis();
        getLogger().info("已启用：间隔 " + cfg.checkIntervalTicks + " tick，寿命 " + cfg.removeAfterSeconds
                + " 秒，目标 " + cfg.entityClasses + "，仅清理死亡尸体=" + cfg.onlyDeathDrops);
    }

    @Override
    public void onDisable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (store != null) {
            store.prune(System.currentTimeMillis(), RECORD_IDLE_MILLIS);
            store.save();
        }
    }

    private void scheduleTask() {
        if (task != null) {
            task.cancel();
        }
        task = Bukkit.getScheduler().runTaskTimer(this, new Runnable() {
            @Override
            public void run() {
                try {
                    tick();
                } catch (Throwable t) {
                    getLogger().warning("扫描时出错: " + t);
                    if (cfg != null && cfg.debug) {
                        t.printStackTrace();
                    }
                }
            }
        }, cfg.checkIntervalTicks, cfg.checkIntervalTicks);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        ScanResult r = scan(null, -1.0D, false);
        if (r.removed > 0 || cfg.debug) {
            lastScan = r.describe();
            getLogger().info("[自动] " + r.describe());
        }
        if (r.removed > 0) {
            store.save();
            lastSave = now;
        } else if (now - lastSave > SAVE_INTERVAL_MILLIS) {
            store.prune(now, RECORD_IDLE_MILLIS);
            store.save();
            lastSave = now;
        }
        deaths.prune(now, Math.max(cfg.deathMatchMillis, 30_000L));
    }

    public CleanerConfig cfg() {
        return cfg;
    }

    public StandStore store() {
        return store;
    }

    public DeathTracker deaths() {
        return deaths;
    }

    public void reloadAll() {
        reloadConfig();
        cfg = CleanerConfig.from(getConfig());
        engine = new CleanerEngine(cfg, store, deaths);
        scheduleTask();
    }

    /* ------------------------------------------------------------------ */
    /* 扫描                                                                */
    /* ------------------------------------------------------------------ */

    private static final class ScanResult {
        int scanned;
        int removed;
        int ejected;
        int kept;
        int failed;

        String describe() {
            return "扫描 " + scanned + " 具尸体，清理 " + removed + "（其中掉刀 " + ejected + "），保留 "
                    + kept + (failed > 0 ? "，失败 " + failed : "");
        }
    }

    private ScanResult scan(World onlyWorld, double radius, boolean dummy) {
        ScanResult res = new ScanResult();
        long now = System.currentTimeMillis();
        Location center = scanCenter;
        for (World world : Bukkit.getWorlds()) {
            if (onlyWorld != null && !world.equals(onlyWorld)) {
                continue;
            }
            if (!cfg.isWorldEnabled(world.getName())) {
                continue;
            }
            List<Entity> entities = new ArrayList<Entity>(world.getEntities());
            for (Entity entity : entities) {
                if (entity == null || entity.isDead()) {
                    continue;
                }
                String className = Reflect.classNameOf(entity);
                if (!cfg.matches(className)) {
                    continue;
                }
                if (radius > 0 && center != null && world.equals(center.getWorld())) {
                    if (entity.getLocation().distanceSquared(center) > radius * radius) {
                        continue;
                    }
                } else if (radius > 0 && center != null) {
                    continue;
                }
                res.scanned++;
                StandInfo info = toInfo(entity, className);
                CleanerEngine.Action action;
                try {
                    action = engine.decide(info, now);
                } catch (Throwable t) {
                    res.failed++;
                    continue;
                }
                if (action == CleanerEngine.Action.KEEP) {
                    res.kept++;
                    continue;
                }
                if (res.removed >= cfg.maxRemovePerCheck) {
                    res.kept++;
                    continue;
                }
                if (apply(entity, info, action)) {
                    res.removed++;
                    if (action == CleanerEngine.Action.EJECT_AND_REMOVE) {
                        res.ejected++;
                    }
                } else {
                    res.failed++;
                }
            }
        }
        lastScan = res.describe();
        return res;
    }

    private volatile Location scanCenter;

    private boolean apply(Entity entity, StandInfo info, CleanerEngine.Action action) {
        if (action == CleanerEngine.Action.EJECT_AND_REMOVE && !ejectBlade(entity)) {
            if (!cfg.forceRemoveWithoutDrop) {
                getLogger().warning("无法取出尸体里的刀，已保留: " + info
                        + "（可在 config.yml 里把 drop-blade 设为 false 或 force-remove-without-drop 设为 true）");
                return false;
            }
            getLogger().warning("无法取出尸体里的刀，按 force-remove-without-drop 直接删除: " + info);
        }
        try {
            entity.remove();
        } catch (Throwable t) {
            return false;
        }
        notifyNearby(entity.getLocation());
        if (cfg.debug) {
            getLogger().info("已清理尸体 " + info);
        }
        return true;
    }

    /** 把刀从尸体里取出来扔到地上，并打上 noBladeStand 防止又被变回尸体。 */
    private boolean ejectBlade(Entity stand) {
        Object handle = Reflect.getHandle(stand);
        if (handle == null) {
            return false;
        }
        Object nmsStack = Reflect.readBlade(handle);
        if (nmsStack == null || Reflect.isStackEmpty(nmsStack)) {
            return false;
        }
        org.bukkit.inventory.ItemStack bukkit = Reflect.toBukkit(nmsStack);
        if (bukkit == null) {
            return false;
        }
        Reflect.clearBlade(handle);
        Location loc = stand.getLocation().clone().add(0.0D, 0.3D, 0.0D);
        final Item item = stand.getWorld().dropItemNaturally(loc, bukkit);
        if (item == null) {
            return false;
        }
        if (!Reflect.markNoBladeStand(item)) {
            getLogger().warning("未能给掉落的刀打上 noBladeStand 标记，它可能被拔刀剑重新变成尸体。");
        }
        if (cfg.droppedBladeDespawnSeconds > 0) {
            final int ticks = cfg.droppedBladeDespawnSeconds * 20;
            Bukkit.getScheduler().runTaskLater(this, new Runnable() {
                @Override
                public void run() {
                    if (item.isValid()) {
                        item.remove();
                    }
                }
            }, ticks);
        }
        return true;
    }

    private void notifyNearby(Location loc) {
        if (cfg.notifyRadius <= 0 || cfg.notifyMessage == null || cfg.notifyMessage.isEmpty()) {
            return;
        }
        if (loc.getWorld() == null) {
            return;
        }
        String msg = color(cfg.notifyMessage);
        double r2 = cfg.notifyRadius * cfg.notifyRadius;
        for (Player p : loc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= r2) {
                p.sendMessage(PREFIX + msg);
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* 对外工具                                                            */
    /* ------------------------------------------------------------------ */

    public void classifyIfTracked(Entity entity) {
        try {
            String className = Reflect.classNameOf(entity);
            if (!cfg.matches(className)) {
                return;
            }
            StandStore.Record rec = engine.classify(toInfo(entity, className), System.currentTimeMillis());
            if (cfg.debug) {
                getLogger().info("[debug] 新尸体 " + className + " -> " + rec.kind);
            }
        } catch (Throwable ignored) {
        }
    }

    public StandInfo toInfo(Entity entity, String className) {
        Object handle = Reflect.getHandle(entity);
        Location loc = entity.getLocation();
        return new StandInfo(entity.getUniqueId().toString(), className,
                entity.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(),
                entity.getTicksLived(), Reflect.hasBlade(handle));
    }

    public void runScan(CommandSender feedback, Location center, double radius) {
        World world = center != null ? center.getWorld() : null;
        scanCenter = center;
        long start = System.currentTimeMillis();
        ScanResult res;
        try {
            res = scan(center != null ? world : null, radius, false);
        } finally {
            scanCenter = null;
        }
        store.save();
        lastSave = System.currentTimeMillis();
        String line = res.describe() + "，耗时 " + (System.currentTimeMillis() - start) + "ms";
        getLogger().info("[手动] " + line);
        if (feedback != null) {
            feedback.sendMessage(PREFIX + line);
        }
    }

    public void listNearby(Player player, double radius, boolean dryRun) {
        World world = player.getWorld();
        Location center = player.getLocation();
        List<Entity> found = new ArrayList<Entity>();
        for (Entity e : world.getEntities()) {
            if (e == null || e.isDead()) {
                continue;
            }
            String className = Reflect.classNameOf(e);
            if (!cfg.matches(className)) {
                continue;
            }
            if (e.getLocation().distanceSquared(center) <= radius * radius) {
                found.add(e);
            }
        }
        Collections.sort(found, new Comparator<Entity>() {
            @Override
            public int compare(Entity a, Entity b) {
                return Double.compare(a.getLocation().distanceSquared(center),
                        b.getLocation().distanceSquared(center));
            }
        });
        if (found.isEmpty()) {
            player.sendMessage(PREFIX + "附近 " + (int) radius + " 格内没有尸体。");
            return;
        }
        long now = System.currentTimeMillis();
        player.sendMessage(PREFIX + (dryRun ? "预演：" : "附近尸体：") + found.size() + " 具");
        int shown = 0;
        for (Entity e : found) {
            if (shown++ >= 20) {
                player.sendMessage(ChatColor.GRAY + "… 还有 " + (found.size() - 20) + " 具");
                break;
            }
            StandInfo info = toInfo(e, Reflect.classNameOf(e));
            CleanerEngine.Action action = dryRun ? engine.decide(info, now) : CleanerEngine.Action.KEEP;
            StandStore.Record rec = store.get(info.key);
            long age = rec == null ? 0 : (now - rec.firstSeen) / 1000L;
            String kindText = rec == null ? "新" : (rec.kind == StandKind.DEATH_DROP ? "死亡尸体" : "其它");
            player.sendMessage(ChatColor.GRAY + " - " + ChatColor.WHITE + info
                    + ChatColor.GRAY + " 距离 " + (int) Math.sqrt(info.distanceSq(center.getX(), center.getY(), center.getZ()))
                    + " 格, " + kindText + ", 已存在 " + age + " 秒"
                    + (info.hasBlade ? ", 有刀" : ", 空")
                    + (dryRun ? ", 判定=" + action : ""));
        }
        if (dryRun) {
            player.sendMessage(ChatColor.GRAY + "（预演不会真的删除任何东西）");
        }
    }

    public void adoptNearby(Player player, double radius) {
        World world = player.getWorld();
        Location center = player.getLocation();
        long now = System.currentTimeMillis();
        int n = 0;
        for (Entity e : new ArrayList<Entity>(world.getEntities())) {
            if (e == null || e.isDead()) {
                continue;
            }
            String className = Reflect.classNameOf(e);
            if (!cfg.matches(className)) {
                continue;
            }
            if (e.getLocation().distanceSquared(center) > radius * radius) {
                continue;
            }
            engine.adopt(toInfo(e, className), now);
            n++;
        }
        store.save();
        player.sendMessage(PREFIX + "已把附近 " + n + " 具尸体登记为死亡尸体，"
                + cfg.removeAfterSeconds + " 秒后会被清理（已存在的按现在开始计时）。");
    }

    /** 管理员排障用：把附近（或全世界）实体的 NMS 类名列出来。 */
    public void dumpClasses(CommandSender sender, Location center, double radius) {
        java.util.Map<String, Integer> counts = new java.util.TreeMap<String, Integer>();
        for (World world : Bukkit.getWorlds()) {
            if (center != null && !world.equals(center.getWorld())) {
                continue;
            }
            if (!cfg.isWorldEnabled(world.getName())) {
                continue;
            }
            for (Entity e : new ArrayList<Entity>(world.getEntities())) {
                if (e == null || e.isDead()) {
                    continue;
                }
                if (center != null && radius > 0
                        && e.getLocation().distanceSquared(center) > radius * radius) {
                    continue;
                }
                String cn = Reflect.classNameOf(e);
                Integer old = counts.get(cn);
                counts.put(cn, old == null ? 1 : old + 1);
            }
        }
        if (counts.isEmpty()) {
            sender.sendMessage(PREFIX + "没有找到实体。");
        }
        for (java.util.Map.Entry<String, Integer> en : counts.entrySet()) {
            sender.sendMessage(ChatColor.GRAY + " " + en.getValue() + "x " + ChatColor.WHITE + en.getKey()
                    + (cfg.matches(en.getKey()) ? ChatColor.GREEN + "  <- 命中清理名单" : ""));
        }
    }

    public String lastScanSummary() {
        return lastScan;
    }

    public void sendConfigSummary(CommandSender sender) {
        sender.sendMessage(PREFIX + "间隔 " + cfg.checkIntervalTicks + " tick / 每次最多 " + cfg.maxRemovePerCheck
                + " 具 / 寿命 " + cfg.removeAfterSeconds + " 秒");
        sender.sendMessage(PREFIX + "仅清理死亡尸体=" + cfg.onlyDeathDrops + "，清理时掉刀=" + cfg.dropBlade
                + "，世界=" + (cfg.worlds.isEmpty() ? "全部" : cfg.worlds.toString())
                + (cfg.worldBlacklist.isEmpty() ? "" : "，排除=" + cfg.worldBlacklist));
        sender.sendMessage(PREFIX + "目标实体=" + cfg.entityClasses);
    }

    public static String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s == null ? "" : s);
    }
}
