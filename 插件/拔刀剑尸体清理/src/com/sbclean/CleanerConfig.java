package com.sbclean;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 插件配置快照（不可变）。所有字段在 /sbclean reload 时整体重建。
 */
public final class CleanerConfig {

    public final int checkIntervalTicks;
    public final int maxRemovePerCheck;
    public final long removeAfterSeconds;
    public final boolean onlyDeathDrops;
    public final boolean dropBlade;
    public final boolean forceRemoveWithoutDrop;
    public final int droppedBladeDespawnSeconds;
    public final Set<String> worlds;
    public final Set<String> worldBlacklist;
    public final long deathMatchMillis;
    public final double deathMatchRadius;
    public final double notifyRadius;
    public final String notifyMessage;
    public final List<String> entityClasses;
    public final boolean debug;

    private CleanerConfig(int checkIntervalTicks, int maxRemovePerCheck, long removeAfterSeconds,
                          boolean onlyDeathDrops, boolean dropBlade, boolean forceRemoveWithoutDrop,
                          int droppedBladeDespawnSeconds, Set<String> worlds, Set<String> worldBlacklist,
                          long deathMatchMillis, double deathMatchRadius, double notifyRadius,
                          String notifyMessage, List<String> entityClasses, boolean debug) {
        this.checkIntervalTicks = checkIntervalTicks;
        this.maxRemovePerCheck = maxRemovePerCheck;
        this.removeAfterSeconds = removeAfterSeconds;
        this.onlyDeathDrops = onlyDeathDrops;
        this.dropBlade = dropBlade;
        this.forceRemoveWithoutDrop = forceRemoveWithoutDrop;
        this.droppedBladeDespawnSeconds = droppedBladeDespawnSeconds;
        this.worlds = worlds;
        this.worldBlacklist = worldBlacklist;
        this.deathMatchMillis = deathMatchMillis;
        this.deathMatchRadius = deathMatchRadius;
        this.notifyRadius = notifyRadius;
        this.notifyMessage = notifyMessage;
        this.entityClasses = entityClasses;
        this.debug = debug;
    }

    public static CleanerConfig from(ConfigurationSection c) {
        int interval = Math.max(20, c.getInt("check-interval-ticks", 100));
        int maxRemove = Math.max(1, c.getInt("max-remove-per-check", 30));
        long life = Math.max(1L, c.getLong("remove-after-seconds", 900L));
        boolean onlyDeath = c.getBoolean("only-death-drops", true);
        boolean eject = c.getBoolean("drop-blade", true);
        boolean force = c.getBoolean("force-remove-without-drop", false);
        int despawn = Math.max(0, c.getInt("dropped-blade-despawn-seconds", 0));
        Set<String> worlds = new LinkedHashSet<String>(lower(c.getStringList("worlds")));
        Set<String> black = new LinkedHashSet<String>(lower(c.getStringList("world-blacklist")));
        long matchMillis = Math.max(1L, c.getLong("death-match-seconds", 15L)) * 1000L;
        double matchRadius = Math.max(0.5D, c.getDouble("death-match-radius", 4.0D));
        double notifyRadius = Math.max(0.0D, c.getDouble("notify-radius", 8.0D));
        String notify = c.getString("notify-message",
                "&8[&b拔刀剑&8] &7一把刀的尸体已被清理，刀已掉落在原地。");
        List<String> classes = new ArrayList<String>(c.getStringList("entity-classes"));
        if (classes.isEmpty()) {
            classes = new ArrayList<String>(Arrays.asList("mods.flammpfeil.slashblade.entity.EntityBladeStand"));
        }
        boolean debug = c.getBoolean("debug", false);
        return new CleanerConfig(interval, maxRemove, life, onlyDeath, eject, force, despawn,
                worlds, black, matchMillis, matchRadius, notifyRadius, notify, classes, debug);
    }

    private static List<String> lower(List<String> in) {
        List<String> out = new ArrayList<String>();
        if (in != null) {
            for (String s : in) {
                if (s != null && !s.trim().isEmpty()) {
                    out.add(s.trim().toLowerCase());
                }
            }
        }
        return out;
    }

    public boolean isWorldEnabled(String worldName) {
        if (worldName == null) {
            return false;
        }
        String key = worldName.toLowerCase();
        if (worldBlacklist.contains(key)) {
            return false;
        }
        return worlds.isEmpty() || worlds.contains(key);
    }

    /** 类名匹配，支持 * 通配符；全名与简名都会尝试。 */
    public boolean matches(String className) {
        if (className == null || className.isEmpty()) {
            return false;
        }
        String simple = className.substring(className.lastIndexOf('.') + 1);
        for (String pattern : entityClasses) {
            if (match(pattern, className)) {
                return true;
            }
            if (pattern.indexOf('.') < 0 && match(pattern, simple)) {
                // 配置里只写了简名，例如 EntityBladeStand
                return true;
            }
            if (pattern.indexOf('*') < 0
                    && match(simple, pattern.substring(pattern.lastIndexOf('.') + 1))) {
                return true;
            }
        }
        return false;
    }

    private static boolean match(String pattern, String value) {
        if (pattern == null || pattern.isEmpty()) {
            return false;
        }
        int star = pattern.indexOf('*');
        if (star < 0) {
            return pattern.equalsIgnoreCase(value);
        }
        StringBuilder rx = new StringBuilder("\\Q");
        for (int i = 0; i < pattern.length(); i++) {
            char ch = pattern.charAt(i);
            if (ch == '*') {
                rx.append("\\E.*\\Q");
            } else {
                rx.append(ch);
            }
        }
        rx.append("\\E");
        try {
            return value.matches(rx.toString());
        } catch (Exception e) {
            return false;
        }
    }
}
