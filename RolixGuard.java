package com.rolix.guard;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * RolixGUARD - Walang makakapaglagay ng command block sa kahit anong world
 * (overworld, nether, end, custom). Walang bypass, kahit OP.
 */
public class RolixGuard extends JavaPlugin implements Listener {

    private static final String PREFIX = ChatColor.DARK_RED + "[RolixGUARD] " + ChatColor.RED;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("RolixGUARD enabled - bawal ang command block sa lahat ng world.");
    }

    private static boolean isCommandBlock(Material m) {
        return m != null && m.name().contains("COMMAND_BLOCK");
    }

    private void warn(Player p) {
        p.sendMessage(PREFIX + "Bawal maglagay ng command block sa server na ito!");
        getLogger().warning(p.getName() + " tried to place a command block in "
                + p.getWorld().getName() + " (OP: " + p.isOp() + ")");
    }

    // 1) Normal na paglalagay ng block
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        if (isCommandBlock(e.getBlockPlaced().getType()) || isCommandBlock(e.getItemInHand().getType())) {
            e.setCancelled(true);
            e.setBuild(false);
            warn(e.getPlayer());
        }
    }

    // 2) Command block minecart (nilalagay sa riles)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (item != null && isCommandBlock(item.getType())) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setCancelled(true);
            warn(e.getPlayer());
        }
    }

    // 3) Anumang spawn ng command block minecart
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(EntitySpawnEvent e) {
        Entity ent = e.getEntity();
        if (ent.getType().name().contains("COMMAND_BLOCK")) {
            e.setCancelled(true);
        }
    }

    // 4) /setblock, /fill, /clone, /execute ... na may command block (kahit OP)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
        if (containsCommandBlock(e.getMessage())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(PREFIX + "Bawal gumamit ng command na may command block!");
        }
    }

    // 5) Console / command block / RCON na nagtatangkang mag-place
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onServerCommand(ServerCommandEvent e) {
        if (containsCommandBlock(e.getCommand())) {
            e.setCancelled(true);
            getLogger().warning("Na-block ang command: " + e.getCommand());
        }
    }

    private boolean containsCommandBlock(String raw) {
        String s = raw.toLowerCase().replace("minecraft:", "");
        if (!s.contains("command_block")) return false;
        String c = s.startsWith("/") ? s.substring(1) : s;
        return c.startsWith("setblock") || c.startsWith("fill") || c.startsWith("clone")
                || c.startsWith("place") || c.startsWith("execute") || c.startsWith("summon")
                || c.startsWith("data") || c.startsWith("worldedit") || c.startsWith("/")
                || c.startsWith("we ") || c.startsWith("set ") || c.startsWith("replace")
                || c.startsWith("fastasyncworldedit") || c.startsWith("fawe");
    }
}
