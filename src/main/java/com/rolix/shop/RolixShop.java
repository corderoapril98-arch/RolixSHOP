package com.rolix.shop;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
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

    private static final int[] SECTION_SLOTS = {9, 10, 11, 12, 13, 14, 15, 16, 17};
    private static final int[] ITEM_SLOTS = {3, 4, 5, 12, 13, 14, 15, 16, 21, 22, 23};
    private static final int BACK_SLOT = 26;
    private static final int MAX_AMOUNT = 2304;

    private Economy econ;
    private File dataFile;
    private YamlConfiguration data;

    private static class Entry {
        final ItemStack item;
        final double price;
        Entry(ItemStack item, double price) { this.item = item; this.price = price; }
    }

    private static class Section {
        final String name;
        final ItemStack icon;
        final Map<Integer, Entry> items = new LinkedHashMap<>();
        Section(String name, ItemStack icon) { this.name = name; this.icon = icon; }
    }

    private final Map<String, Section> sections = new LinkedHashMap<>();

    private static class MainHolder implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }

    private static class SectionHolder implements InventoryHolder {
        final String key;
        SectionHolder(String key) { this.key = key; }
        public Inventory getInventory() { return null; }
    }

    private static class PurchaseHolder implements InventoryHolder {
        final String key;
        final int slot;
        int amount = 1;
        PurchaseHolder(String key, int slot) { this.key = key; this.slot = slot; }
        public Inventory getInventory() { return null; }
    }

    @Override
    public void onEnable() {
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().severe("No economy plugin found (Vault). Disabling RolixSHOP.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        econ = rsp.getProvider();

        getDataFolder().mkdirs();
        dataFile = new File(getDataFolder(), "data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        load();

        getServer().getPluginManager().registerEvents(this, this);
        getCommand("shop").setExecutor(this);
        getCommand("shop").setTabCompleter(this);
    }

    // ---------- Data ----------
    private void load() {
        sections.clear();
        ConfigurationSection root = data.getConfigurationSection("sections");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            String name = data.getString("sections." + key + ".name", key);
            ItemStack icon = data.getItemStack("sections." + key + ".icon");
            if (icon == null) icon = new ItemStack(Material.CHEST);
            Section s = new Section(name, icon);
            ConfigurationSection its = data.getConfigurationSection("sections." + key + ".items");
            if (its != null) {
                for (String slotKey : its.getKeys(false)) {
                    ItemStack is = data.getItemStack("sections." + key + ".items." + slotKey + ".item");
                    if (is == null) continue;
                    double price = data.getDouble("sections." + key + ".items." + slotKey + ".price");
                    s.items.put(Integer.parseInt(slotKey), new Entry(is, price));
                }
            }
            sections.put(key, s);
        }
    }

    private void save() {
        data.set("sections", null);
        for (Map.Entry<String, Section> se : sections.entrySet()) {
            String base = "sections." + se.getKey();
            data.set(base + ".name", se.getValue().name);
            data.set(base + ".icon", se.getValue().icon);
            for (Map.Entry<Integer, Entry> ie : se.getValue().items.entrySet()) {
                data.set(base + ".items." + ie.getKey() + ".item", ie.getValue().item);
                data.set(base + ".items." + ie.getKey() + ".price", ie.getValue().price);
            }
        }
        try {
            data.save(dataFile);
        } catch (IOException ex) {
            getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }

    // ---------- Helpers ----------
    private String fmt(double d) {
        return String.format("%,.2f", d);
    }

    private String pretty(String name) {
        return name.replace('_', ' ');
    }

    private ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        it.setItemMeta(meta);
        return it;
    }

    // ---------- GUIs ----------
    private void openMain(Player p) {
        Inventory inv = Bukkit.createInventory(new MainHolder(), 27, "SHOP");
        int i = 0;
        for (Section s : sections.values()) {
            if (i >= SECTION_SLOTS.length) break;
            ItemStack icon = s.icon.clone();
            icon.setAmount(1);
            ItemMeta meta = icon.getItemMeta();
            meta.setDisplayName(ChatColor.GOLD + pretty(s.name));
            meta.setLore(Arrays.asList(
                    ChatColor.GRAY + "" + s.items.size() + " item(s)",
                    ChatColor.YELLOW + "Click to open"));
            icon.setItemMeta(meta);
            inv.setItem(SECTION_SLOTS[i], icon);
            i++;
        }
        p.openInventory(inv);
    }

    private void openSection(Player p, String key) {
        Section s = sections.get(key);
        if (s == null) {
            openMain(p);
            return;
        }
        Inventory inv = Bukkit.createInventory(new SectionHolder(key), 27, "SHOP - " + pretty(s.name));
        for (Map.Entry<Integer, Entry> e : s.items.entrySet()) {
            ItemStack display = e.getValue().item.clone();
            ItemMeta meta = display.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add("");
            lore.add(ChatColor.GOLD + "Price: " + ChatColor.YELLOW + "$" + fmt(e.getValue().price));
            lore.add(ChatColor.GRAY + "Click to purchase");
            meta.setLore(lore);
            display.setItemMeta(meta);
            inv.setItem(e.getKey(), display);
        }
        inv.setItem(BACK_SLOT, named(Material.ARROW, ChatColor.RED + "Back"));
        p.openInventory(inv);
    }

    private void openPurchase(Player p, String key, int slot) {
        PurchaseHolder holder = new PurchaseHolder(key, slot);
        Inventory inv = Bukkit.createInventory(holder, 27, "PURCHASE");
        renderPurchase(inv, holder);
        p.openInventory(inv);
    }

    private void renderPurchase(Inventory inv, PurchaseHolder h) {
        Entry entry = sections.get(h.key).items.get(h.slot);
        double unit = entry.price;
        double total = unit * h.amount;

        // Bulk Buy (bundle)
        ItemStack bundle = named(Material.BUNDLE, ChatColor.GOLD + "Bulk Buy",
                ChatColor.YELLOW + "Total: $" + fmt(total),
                ChatColor.GRAY + "Per item: $" + fmt(unit));
        ItemMeta bm = bundle.getItemMeta();
        bm.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        bundle.setItemMeta(bm);
        inv.setItem(4, bundle);

        // Napiling item
        ItemStack sel = entry.item.clone();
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
                ChatColor.GRAY + "Return to section"));

        inv.setItem(22, named(Material.LIME_DYE, ChatColor.GREEN + "Confirm Purchase",
                ChatColor.GRAY + "Buy " + h.amount + "x",
                ChatColor.GRAY + "Total: $" + fmt(total)));
    }

    // ---------- Click handling ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof MainHolder) && !(holder instanceof SectionHolder)
                && !(holder instanceof PurchaseHolder)) return;

        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) return;
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(top)) return;
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();

        if (holder instanceof MainHolder) {
            int idx = -1;
            for (int i = 0; i < SECTION_SLOTS.length; i++) {
                if (SECTION_SLOTS[i] == slot) { idx = i; break; }
            }
            if (idx == -1 || idx >= sections.size()) return;
            String key = new ArrayList<>(sections.keySet()).get(idx);
            openSection(p, key);
            return;
        }

        if (holder instanceof SectionHolder) {
            SectionHolder sh = (SectionHolder) holder;
            Section s = sections.get(sh.key);
            if (s == null) { p.closeInventory(); return; }
            if (slot == BACK_SLOT) { openMain(p); return; }
            if (s.items.containsKey(slot)) openPurchase(p, sh.key, slot);
            return;
        }

        PurchaseHolder h = (PurchaseHolder) holder;
        Section sec = sections.get(h.key);
        if (sec == null || !sec.items.containsKey(h.slot)) {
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
                openSection(p, h.key);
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
        if (holder instanceof MainHolder || holder instanceof SectionHolder || holder instanceof PurchaseHolder) {
            e.setCancelled(true);
        }
    }

    private void buy(Player p, PurchaseHolder h) {
        Section sec = sections.get(h.key);
        Entry entry = sec == null ? null : sec.items.get(h.slot);
        if (entry == null) {
            p.closeInventory();
            return;
        }
        double total = entry.price * h.amount;
        if (!econ.has(p, total)) {
            p.sendMessage(ChatColor.RED + "You do not have enough money! Required: $" + fmt(total));
            return;
        }
        econ.withdrawPlayer(p, total);

        ItemStack base = entry.item.clone();
        int remaining = h.amount;
        int max = base.getMaxStackSize();
        while (remaining > 0) {
            ItemStack give = base.clone();
            give.setAmount(Math.min(max, remaining));
            remaining -= give.getAmount();
            Map<Integer, ItemStack> left = p.getInventory().addItem(give);
            for (ItemStack l : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), l);
        }
        p.sendMessage(ChatColor.GREEN + "You bought " + h.amount + "x for $" + fmt(total) + "!");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    // ---------- Commands ----------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("This command can only be used by players.");
            return true;
        }
        Player p = (Player) sender;

        if (args.length == 0 || args[0].equalsIgnoreCase("open")) {
            if (!p.hasPermission("rolixshop.use")) {
                p.sendMessage(ChatColor.RED + "You do not have permission.");
                return true;
            }
            openMain(p);
            return true;
        }

        if (!p.hasPermission("rolixshop.admin")) {
            p.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("addsection")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.RED + "Usage: /shop addsection <name> (hold the item to use as the icon)");
                return true;
            }
            String name = args[1];
            if (!name.matches("[A-Za-z0-9_\\-]+")) {
                p.sendMessage(ChatColor.RED + "Only letters, numbers, _ and - are allowed in the name (no spaces).");
                return true;
            }
            if (sections.containsKey(name.toLowerCase())) {
                p.sendMessage(ChatColor.RED + "A section with that name already exists.");
                return true;
            }
            if (sections.size() >= SECTION_SLOTS.length) {
                p.sendMessage(ChatColor.RED + "Sections are full (max " + SECTION_SLOTS.length + ").");
                return true;
            }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand == null || hand.getType() == Material.AIR) {
                p.sendMessage(ChatColor.RED + "Hold the item you want to use as the section icon!");
                return true;
            }
            ItemStack icon = hand.clone();
            icon.setAmount(1);
            sections.put(name.toLowerCase(), new Section(name, icon));
            save();
            p.sendMessage(ChatColor.GREEN + "Section " + name + " created.");
            return true;
        }

        if (sub.equals("removesection")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.RED + "Usage: /shop removesection <name>");
                return true;
            }
            if (sections.remove(args[1].toLowerCase()) == null) {
                p.sendMessage(ChatColor.RED + "That section does not exist.");
                return true;
            }
            save();
            p.sendMessage(ChatColor.GREEN + "Section " + args[1] + " removed.");
            return true;
        }

        if (sub.equals("addhanditem")) {
            if (args.length < 3) {
                p.sendMessage(ChatColor.RED + "Usage: /shop addhanditem <section> <price>");
                return true;
            }
            Section s = sections.get(args[1].toLowerCase());
            if (s == null) {
                p.sendMessage(ChatColor.RED + "That section does not exist. Create it first: /shop addsection <name>");
                return true;
            }
            double price;
            try {
                price = Double.parseDouble(args[2]);
            } catch (NumberFormatException ex) {
                p.sendMessage(ChatColor.RED + "Invalid price!");
                return true;
            }
            if (price < 0 || Double.isNaN(price) || Double.isInfinite(price)) {
                p.sendMessage(ChatColor.RED + "Invalid price!");
                return true;
            }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand == null || hand.getType() == Material.AIR) {
                p.sendMessage(ChatColor.RED + "You are not holding an item!");
                return true;
            }
            int free = -1;
            for (int slot : ITEM_SLOTS) {
                if (!s.items.containsKey(slot)) { free = slot; break; }
            }
            if (free == -1) {
                p.sendMessage(ChatColor.RED + "This section is full! Use /shop removeitem <section> <slot>.");
                return true;
            }
            ItemStack toAdd = hand.clone();
            toAdd.setAmount(1);
            s.items.put(free, new Entry(toAdd, price));
            save();
            p.sendMessage(ChatColor.GREEN + "Added to " + pretty(s.name) + " (slot " + free + ") for $" + fmt(price));
            return true;
        }

        if (sub.equals("removeitem")) {
            if (args.length < 3) {
                p.sendMessage(ChatColor.RED + "Usage: /shop removeitem <section> <slot>");
                return true;
            }
            Section s = sections.get(args[1].toLowerCase());
            if (s == null) {
                p.sendMessage(ChatColor.RED + "That section does not exist.");
                return true;
            }
            int slot;
            try {
                slot = Integer.parseInt(args[2]);
            } catch (NumberFormatException ex) {
                p.sendMessage(ChatColor.RED + "Invalid slot!");
                return true;
            }
            if (s.items.remove(slot) == null) {
                p.sendMessage(ChatColor.RED + "There is no item in that slot.");
                return true;
            }
            save();
            p.sendMessage(ChatColor.GREEN + "Item removed from slot " + slot + ".");
            return true;
        }

        p.sendMessage(ChatColor.RED + "Usage: /shop [addsection <name> | removesection <name> | addhanditem <section> <price> | removeitem <section> <slot>]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("rolixshop.admin")) return out;
        if (args.length == 1) {
            for (String s : new String[]{"open", "addsection", "removesection", "addhanditem", "removeitem"}) {
                if (s.startsWith(args[0].toLowerCase())) out.add(s);
            }
        } else if (args.length == 2) {
            String a = args[0].toLowerCase();
            if (a.equals("removesection") || a.equals("addhanditem") || a.equals("removeitem")) {
                for (Section s : sections.values()) {
                    if (s.name.toLowerCase().startsWith(args[1].toLowerCase())) out.add(s.name);
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("removeitem")) {
            Section s = sections.get(args[1].toLowerCase());
            if (s != null) for (int slot : s.items.keySet()) out.add(String.valueOf(slot));
        }
        return out;
    }
}
