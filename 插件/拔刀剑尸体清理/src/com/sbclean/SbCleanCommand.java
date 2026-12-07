package com.sbclean;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class SbCleanCommand implements CommandExecutor, TabCompleter {

    private final SlashBladeCleanerPlugin plugin;

    public SbCleanCommand(SlashBladeCleanerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("sbclean.admin")) {
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + ChatColor.RED + "你没有权限。");
            return true;
        }
        String sub = args.length == 0 ? "help" : args[0].toLowerCase();
        if ("reload".equals(sub)) {
            plugin.reloadAll();
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "配置已重载。");
            plugin.sendConfigSummary(sender);
            return true;
        }
        if ("info".equals(sub)) {
            plugin.sendConfigSummary(sender);
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "已登记尸体: " + plugin.store().size()
                    + " (死亡尸体 " + plugin.store().countKind(StandKind.DEATH_DROP)
                    + " / 其它 " + plugin.store().countKind(StandKind.PLACED) + ")");
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "上次扫描: " + plugin.lastScanSummary());
            return true;
        }
        if ("run".equals(sub)) {
            double radius = args.length > 1 ? parseDouble(args[1], -1.0D) : -1.0D;
            Location center = radius > 0 && sender instanceof Player ? ((Player) sender).getLocation() : null;
            if (radius > 0 && center == null) {
                sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + ChatColor.RED + "只有玩家可以用带半径的清理。");
                return true;
            }
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "开始扫描…");
            plugin.runScan(sender, center, radius);
            return true;
        }
        if ("list".equals(sub) || "test".equals(sub)) {
            double radius = args.length > 1 ? parseDouble(args[1], 32.0D) : 32.0D;
            if (!(sender instanceof Player)) {
                sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + ChatColor.RED + "该命令需要玩家执行。");
                return true;
            }
            plugin.listNearby((Player) sender, radius, "test".equals(sub));
            return true;
        }
        if ("debug".equals(sub)) {
            double radius = args.length > 1 ? parseDouble(args[1], 64.0D) : 64.0D;
            Location center = sender instanceof Player ? ((Player) sender).getLocation() : null;
            sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "实体类名清单"
                    + (center == null ? "（全世界）" : "（附近 " + (int) radius + " 格）") + "：");
            plugin.dumpClasses(sender, center, radius);
            return true;
        }
        if ("adopt".equals(sub)) {
            double radius = args.length > 1 ? parseDouble(args[1], 32.0D) : 32.0D;
            if (!(sender instanceof Player)) {
                sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + ChatColor.RED + "该命令需要玩家执行。");
                return true;
            }
            plugin.adoptNearby((Player) sender, radius);
            return true;
        }
        sendHelp(sender, label);
        return true;
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(SlashBladeCleanerPlugin.PREFIX + "拔刀剑尸体自动清理 v" + plugin.getDescription().getVersion());
        sender.sendMessage(ChatColor.GRAY + "/" + label + " info " + ChatColor.DARK_GRAY + "- 查看配置与统计");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " run [半径] " + ChatColor.DARK_GRAY + "- 立刻扫描一次");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " list [半径] " + ChatColor.DARK_GRAY + "- 列出附近的尸体");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " test [半径] " + ChatColor.DARK_GRAY + "- 预演：只报告会清理什么，不动手");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " adopt [半径] " + ChatColor.DARK_GRAY + "- 把附近已有尸体登记为死亡尸体");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " debug [半径] " + ChatColor.DARK_GRAY + "- 打印实体类名，方便写配置");
        sender.sendMessage(ChatColor.GRAY + "/" + label + " reload " + ChatColor.DARK_GRAY + "- 重载配置");
    }

    private static double parseDouble(String s, double def) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<String>();
            for (String s : Arrays.asList("info", "run", "list", "test", "adopt", "debug", "reload", "help")) {
                if (s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2) {
            return Arrays.asList("16", "32", "64", "128");
        }
        return Collections.emptyList();
    }
}
