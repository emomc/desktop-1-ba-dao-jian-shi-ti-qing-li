package com.sbclean;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;

/** 记录死亡点、并在尸体刚生成时就打上“死亡尸体”的标记。 */
public final class DeathListener implements Listener {

    private final SlashBladeCleanerPlugin plugin;

    public DeathListener(SlashBladeCleanerPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (event.getEntity() == null) {
            return;
        }
        Location loc = event.getEntity().getLocation();
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        // PlayerDeathEvent 是 EntityDeathEvent 的子类，这里一并覆盖玩家与怪物
        plugin.deaths().add(loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ(),
                System.currentTimeMillis());
        if (plugin.cfg().debug) {
            plugin.getLogger().info("[debug] 记录死亡点 " + event.getEntityType() + " @ "
                    + loc.getWorld().getName() + " " + Math.round(loc.getX()) + ","
                    + Math.round(loc.getY()) + "," + Math.round(loc.getZ())
                    + "（缓存 " + plugin.deaths().size() + " 个）");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (entity == null) {
            return;
        }
        plugin.classifyIfTracked(entity);
    }
}
