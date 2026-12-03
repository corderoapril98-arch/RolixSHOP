package com.rolix.shop;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class RolixShop extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final int[] SHOP_SLOTS = {3, 4, 5, 12, 13, 14, 15, 16, 21, 22, 23};
    private static final int MAX_AMOUNT = 2304;

    private Economy econ;
    private File dataFile;
    private YamlConfiguration data;
    private final Map<Integer, ItemStack> items = new LinkedHashMap<>();
    private final Map<Integer, Double> prices = new HashMap<>();

    private static class ShopHolder implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }

    private static class PurchaseHolder implements InventoryHolder {
        final int shopSlot;
        int amount = 1;
        PurchaseHolder(int shopSlot) { this.shopSlot = shopSlot; }
        public Inventory getInventory() { return null; }
    }

    @Override
    public void onEnable() {
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().severe("Walang economy plugin (Vault). Dini-disable ang RolixSHOP.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        econ = rsp.getProvider();

        getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        load();

        getServer().getPluginManager().registerEvents(this, this);
        getCommand("rolixshop").setExecutor(this);
        getCommand("rolixshop").setTabCompleter(this);
    }

    private void load() {
        items.clear();
        prices.clear();
        if (data.getConfigurationSection("items") == null) return;
        for (String key : data.getConfigurationSection("items").getKeys(false)) {
            int slot = Integer.parseInt(key);
            ItemStack is = data.getItemStack("items." + key + ".item");
            if (is == null) continue;
            items.put(slot, is);
            prices.put(slot, data.getDouble("items." + key + ".price"));
        }
    }

    private void save() {
        data.set("items", null);
        for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            data.set("items." + e.getKey() + ".item", e.getValue());
            data.set("items." + e.getKey() + ".price", prices.get(e.getKey()));
        }
        try {
            data.save(dataFile);
        } catch (IOException ex) {
            getLogger().severe("Hindi ma-save ang data.yml: " + ex.getMessage());
        }
    }

    private String fmt(double d) {
        return String.format("%,.2f", d);
    }

    private ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        it.setItemMeta(meta);
        return it;
    }

    private void openShop(Player p) {
        Inventory inv = Bukkit.createInventory(new ShopHolder(), 27, "SHOP");
        for (Map.Entry<Integer, ItemStack> e : items.entrySet()) {
            ItemStack display = e.getValue().clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add("");
            lore.add(ChatColor.GOLD + "Price: " + ChatColor.YELLOW + "$" + fmt(prices.get(e.getKey())));
            lore.add(ChatColor.GRAY + "Click to purchase");
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(e.getKey(), display);
        }
        p.openInventory(inv);
    }

    private void openPurchase(Player p, int shopSlot, int amount) {
        PurchaseHolder holder = new PurchaseHolder(shopSlot);
        holder.amount = amount;
        Inventory inv = Bukkit.createInventory(holder, 27, "PURCHASE");
        renderPurchase(inv, holder);
        p.openInventory(inv);
    }

    private void renderPurchase(Inventory inv, PurchaseHolder h) {
        double unit = prices.get(h.shopSlot);
        double total = unit * h.amount;

        inv.setItem(4, named(Material.BUNDLE, ChatColor.GOLD + "Total Price",
                ChatColor.YELLOW + "$" + fmt(total),
                ChatColor.GRAY + "Per item: $" + fmt(unit)));

        ItemStack sel = items.get(h.shopSlot).clone();
        sel.setAmount(Math.min(h.amount, sel.getMaxStackSize()));
        ItemMeta m = sel.getItemMeta();
        List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
        lore.add("");
        lore.add(ChatColor.GOLD + "Amount: " + ChatColor.YELLOW + h.amount);
        lore.add(ChatColor.GOLD + "Total: " + ChatColor.YELLOW + "$" + fmt(total));
        m.setLore(lore);
        sel.setItemMeta(m);
        inv.setItem(13, sel);

        inv.setItem(10, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "-64"));
        inv.setItem(11, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "-10"));
        inv.setItem(12, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "-1"));

        inv.setItem(14, named(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + "+1"));
        inv.setItem(15, named(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + "+10"));
        inv.setItem(16, named(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + "+64"));

        inv.setItem(18, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "Cancel",
                ChatColor.GRAY + "Bumalik sa shop"));

        inv.setItem(22, named(Material.LIME_DYE, ChatColor.GREEN + "Confirm Purchase",
                ChatColor.GRAY + "Bilhin ang " + h.amount + "x",
                ChatColor.GRAY + "Total: $" + fmt(total)));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof ShopHolder) && !(holder instanceof PurchaseHolder)) return;

        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) return;
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(top)) return;
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();

        if (holder instanceof ShopHolder) {
            if (items.containsKey(slot)) openPurchase(p, slot, 1);
            return;
        }

        PurchaseHolder h = (PurchaseHolder) holder;
        if (!items.containsKey(h.shopSlot)) {
            p.closeInventory();
            return;
        }

        switch (slot) {
            case 10: h.amount -= 64; break;
            case 11: h.amount -= 10; break;
            case 12: h.amount -= 1; break;
            case 14: h.amount += 1; break;
            case 15: h.amount += 10; break;
            case 16: h.amount += 64; break;
            case 18:
                openShop(p);
                return;
            case 22:
                buy(p, h);
                return;
            default:
                return;
        }
        h.amount = Math.max(1, Math.min(MAX_AMOUNT, h.amount));
        renderPurchase(top, h);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof ShopHolder || holder instanceof PurchaseHolder) e.setCancelled(true);
    }

    private void buy(Player p, PurchaseHolder h) {
        double total = prices.get(h.shopSlot) * h.amount;
        if (!econ.has(p, total)) {
            p.sendMessage(ChatColor.RED + "Kulang ang pera mo! Kailangan: $" + fmt(total));
            return;
        }
        econ.withdrawPlayer(p, total);

        ItemStack base = items.get(h.shopSlot).clone();
        int remaining = h.amount;
        int max = base.getMaxStackSize();
        while (remaining > 0) {
            ItemStack give = base.clone();
            give.setAmount(Math.min(max, remaining));
            remaining -= give.getAmount();
            Map<Integer, ItemStack> left = p.getInventory().addItem(give);
            for (ItemStack l : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), l);
        }
        p.sendMessage(ChatColor.GREEN + "Nabili mo ang " + h.amount + "x item sa halagang $" + fmt(total) + "!");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Pang-player lang ang command na ito.");
            return true;
        }
        Player p = (Player) sender;

        if (args.length == 0 || args[0].equalsIgnoreCase("open")) {
            if (!p.hasPermission("rolixshop.use")) {
                p.sendMessage(ChatColor.RED + "Wala kang permission.");
                return true;
            }
            openShop(p);
            return true;
        }

        if (!p.hasPermission("rolixshop.admin")) {
            p.sendMessage(ChatColor.RED + "Wala kang permission.");
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("addhanditem")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.RED + "Gamit: /rolixshop addhanditem <price>");
                return true;
            }
            double price;
            try {
                price = Double.parseDouble(args[1]);
            } catch (NumberFormatException ex) {
                p.sendMessage(ChatColor.RED + "Maling price!");
                return true;
            }
            if (price < 0 || Double.isNaN(price) || Double.isInfinite(price)) {
                p.sendMessage(ChatColor.RED + "Maling price!");
                return true;
            }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand == null || hand.getType() == Material.AIR) {
                p.sendMessage(ChatColor.RED + "Walang hawak mong item!");
                return true;
            }
            int free = -1;
            for (int s : SHOP_SLOTS) {
                if (!items.containsKey(s)) { free = s; break; }
            }
            if (free == -1) {
                p.sendMessage(ChatColor.RED + "Puno na ang shop! Gamitin ang /rolixshop removeitem <slot>.");
                return true;
            }
            ItemStack toAdd = hand.clone();
            toAdd.setAmount(1);
            items.put(free, toAdd);
            prices.put(free, price);
            save();
            p.sendMessage(ChatColor.GREEN + "Nadagdag sa RolixSHOP (slot " + free + ") sa halagang $" + fmt(price));
            return true;
        }

        if (sub.equals("removeitem")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.RED + "Gamit: /rolixshop removeitem <slot>");
                return true;
            }
            int slot;
            try {
                slot = Integer.parseInt(args[1]);
            } catch (NumberFormatException ex) {
                p.sendMessage(ChatColor.RED + "Maling slot!");
                return true;
            }
            if (items.remove(slot) == null) {
                p.sendMessage(ChatColor.RED + "Walang item sa slot na iyon.");
                return true;
            }
            prices.remove(slot);
            save();
            p.sendMessage(ChatColor.GREEN + "Natanggal ang item sa slot " + slot + ".");
            return true;
        }

        if (sub.equals("demo")) {
            Material[] mats = {
                    Material.NETHER_STAR, Material.OBSIDIAN, Material.LECTERN,
                    Material.END_STONE, Material.NETHER_WART_BLOCK, Material.TOTEM_OF_UNDYING,
                    Material.SUGAR_CANE, Material.OAK_LOG,
                    Material.PURPUR_BLOCK, Material.REDSTONE, Material.GRINDSTONE
            };
            items.clear();
            prices.clear();
            for (int i = 0; i < SHOP_SLOTS.length; i++) {
                items.put(SHOP_SLOTS[i], new ItemStack(mats[i]));
                prices.put(SHOP_SLOTS[i], 100.0);
            }
            save();
            p.sendMessage(ChatColor.GREEN + "Na-load ang demo items (lahat $100).");
            return true;
        }

        p.sendMessage(ChatColor.RED + "Gamit: /rolixshop [open|addhanditem <price>|removeitem <slot>|demo]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : new String[]{"open", "addhanditem", "removeitem", "demo"}) {
                if (s.startsWith(args[0].toLowerCase())) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("removeitem")) {
            for (int s : items.keySet()) out.add(String.valueOf(s));
        }
        return out;
    }
}
