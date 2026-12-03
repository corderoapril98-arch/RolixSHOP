package com.rolix.shop;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class RolixShop extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final int DATA_VERSION = 2;
    private static final int MAIN_SIZE = 36;
    private static final int[] MAIN_ORDER = {10, 11, 12, 13, 14, 15, 16, 21, 22, 23, 19, 20, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private static final String[] BLOCK_EXCLUDE = {
            "NETHER", "CRIMSON", "WARPED", "DIAMOND", "SOUL_", "BASALT", "BLACKSTONE", "MAGMA", "GLOWSTONE",
            "SHROOMLIGHT", "ANCIENT_DEBRIS", "QUARTZ", "END_", "ENDER", "CHORUS", "PURPUR", "SHULKER", "DRAGON",
            "REDSTONE", "PISTON", "OBSERVER", "DISPENSER", "DROPPER", "HOPPER", "REPEATER", "COMPARATOR", "LEVER",
            "BUTTON", "PRESSURE_PLATE", "TRIPWIRE", "DAYLIGHT", "TARGET", "NOTE_BLOCK", "TNT", "RAIL", "SLIME_BLOCK",
            "HONEY_BLOCK", "LIGHTNING_ROD", "CRAFTER", "WOOL", "TERRACOTTA", "CONCRETE", "STAINED_GLASS", "CARPET",
            "_BED", "BANNER", "CANDLE", "COMMAND_BLOCK", "BARRIER", "BEDROCK", "SPAWNER", "STRUCTURE", "JIGSAW",
            "LIGHT", "REINFORCED", "VAULT", "FARMLAND", "DIRT_PATH", "FROGSPAWN", "BUDDING", "PETRIFIED", "TEST_",
            "HEAD", "SKULL"
    };

    private Economy econ;
    private File dataFile;
    private YamlConfiguration data;

    private static class Entry {
        final ItemStack item;
        double price;
        Entry(ItemStack item, double price) { this.item = item; this.price = price; }
    }

    private static class Section {
        final String name;
        final ItemStack icon;
        final int slot;
        final int perPage;
        final List<Entry> items = new ArrayList<>();
        Section(String name, ItemStack icon, int slot, int perPage) {
            this.name = name;
            this.icon = icon;
            this.slot = slot;
            this.perPage = perPage;
        }
    }

    private final Map<String, Section> sections = new LinkedHashMap<>();

    // ---------- Holders ----------
    private static class MainHolder implements InventoryHolder {
        public Inventory getInventory() { return null; }
    }

    private static class SectionHolder implements InventoryHolder {
        final String key;
        final int page;
        SectionHolder(String key, int page) { this.key = key; this.page = page; }
        public Inventory getInventory() { return null; }
    }

    private static class BuyHolder implements InventoryHolder {
        final String key;
        final int idx;
        BuyHolder(String key, int idx) { this.key = key; this.idx = idx; }
        public Inventory getInventory() { return null; }
    }

    private static class StacksHolder implements InventoryHolder {
        final String key;
        final int idx;
        StacksHolder(String key, int idx) { this.key = key; this.idx = idx; }
        public Inventory getInventory() { return null; }
    }

    // ---------- Enable ----------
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

        if (data.getInt("dataVersion", 1) == DATA_VERSION) {
            load();
        } else {
            setupDefaults();
            save();
        }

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
            String base = "sections." + key;
            String name = data.getString(base + ".name", key);
            ItemStack icon = data.getItemStack(base + ".icon");
            if (icon == null) icon = new ItemStack(Material.CHEST);
            int slot = data.getInt(base + ".slot", -1);
            int perPage = clampPerPage(data.getInt(base + ".perpage", 28));
            Section s = new Section(name, icon, slot, perPage);
            for (int i = 0; data.contains(base + ".items." + i); i++) {
                ItemStack is = data.getItemStack(base + ".items." + i + ".item");
                double price = data.getDouble(base + ".items." + i + ".price");
                if (is != null) s.items.add(new Entry(is, price));
            }
            sections.put(key, s);
        }
    }

    private void save() {
        data.set("dataVersion", DATA_VERSION);
        data.set("sections", null);
        for (Map.Entry<String, Section> se : sections.entrySet()) {
            String base = "sections." + se.getKey();
            Section s = se.getValue();
            data.set(base + ".name", s.name);
            data.set(base + ".icon", s.icon);
            data.set(base + ".slot", s.slot);
            data.set(base + ".perpage", s.perPage);
            for (int i = 0; i < s.items.size(); i++) {
                data.set(base + ".items." + i + ".item", s.items.get(i).item);
                data.set(base + ".items." + i + ".price", s.items.get(i).price);
            }
        }
        try {
            data.save(dataFile);
        } catch (IOException ex) {
            getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }

    // ---------- Helpers ----------
    private int clampPerPage(int n) {
        return Math.max(7, Math.min(28, n));
    }

    private String money(double d) {
        if (d == Math.floor(d) && !Double.isInfinite(d)) return String.format("%,d", (long) d);
        return String.format("%,.2f", d);
    }

    private String pretty(String name) {
        return name.replace('_', ' ');
    }

    private String nice(Material m) {
        String[] parts = m.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : parts) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private String itemName(ItemStack it) {
        ItemMeta meta = it.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        return nice(it.getType());
    }

    private ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack priced(Entry en) {
        ItemStack it = en.item.clone();
        ItemMeta meta = it.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add(ChatColor.GRAY + "Buy price: " + ChatColor.GREEN + "$" + money(en.price));
        meta.setLore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private int gridSlot(int i) {
        return 10 + 9 * (i / 7) + (i % 7);
    }

    private int pageCount(Section s) {
        return Math.max(1, (s.items.size() + s.perPage - 1) / s.perPage);
    }

    private int pageItemCount(Section s, int page) {
        int left = s.items.size() - page * s.perPage;
        return Math.max(0, Math.min(s.perPage, left));
    }

    private int rowsFor(int count) {
        return Math.max(1, (count + 6) / 7) + 2;
    }

    private boolean slotTaken(int slot) {
        for (Section s : sections.values()) {
            if (s.slot == slot) return true;
        }
        return false;
    }

    private Enchantment ench(String key) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
    }

    // ---------- GUIs ----------
    private void openMain(Player p) {
        Inventory inv = Bukkit.createInventory(new MainHolder(), MAIN_SIZE, "SHOP");
        for (Section s : sections.values()) {
            if (s.slot < 0 || s.slot >= MAIN_SIZE) continue;
            ItemStack icon = s.icon.clone();
            icon.setAmount(1);
            ItemMeta meta = icon.getItemMeta();
            meta.setDisplayName(ChatColor.GREEN + pretty(s.name));
            meta.setLore(Arrays.asList(ChatColor.GRAY + "Click to browse"));
            icon.setItemMeta(meta);
            inv.setItem(s.slot, icon);
        }
        p.openInventory(inv);
    }

    private void openSection(Player p, String key, int page) {
        Section s = sections.get(key);
        if (s == null) {
            openMain(p);
            return;
        }
        int pages = pageCount(s);
        if (page > pages - 1) page = pages - 1;
        if (page < 0) page = 0;
        int count = pageItemCount(s, page);
        int rows = rowsFor(count);
        Inventory inv = Bukkit.createInventory(new SectionHolder(key, page), rows * 9, pretty(s.name).toUpperCase());
        int start = page * s.perPage;
        for (int i = 0; i < count; i++) {
            inv.setItem(gridSlot(i), priced(s.items.get(start + i)));
        }
        int base = (rows - 1) * 9;
        inv.setItem(base + 4, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "Back"));
        if (page > 0) inv.setItem(base + 3, named(Material.ARROW, ChatColor.YELLOW + "Previous Page"));
        if (page < pages - 1) inv.setItem(base + 5, named(Material.ARROW, ChatColor.YELLOW + "Next Page"));
        p.openInventory(inv);
    }

    private ItemStack qtyPane(int n) {
        ItemStack it = named(Material.LIME_STAINED_GLASS_PANE, ChatColor.GREEN + "Buy " + n);
        it.setAmount(n);
        return it;
    }

    private void openBuy(Player p, String key, int idx) {
        Section s = sections.get(key);
        if (s == null || idx < 0 || idx >= s.items.size()) {
            openMain(p);
            return;
        }
        Entry en = s.items.get(idx);
        Inventory inv = Bukkit.createInventory(new BuyHolder(key, idx), 36,
                ChatColor.DARK_GRAY + "BUYING " + ChatColor.GRAY + itemName(en.item));
        inv.setItem(13, priced(en));
        inv.setItem(15, qtyPane(1));
        inv.setItem(16, qtyPane(10));
        inv.setItem(17, qtyPane(64));
        inv.setItem(21, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "Back"));
        inv.setItem(22, named(Material.BUNDLE, ChatColor.GREEN + "" + ChatColor.BOLD + "BUY MORE",
                ChatColor.GRAY + "Buy 1 to 9 whole stacks"));
        p.openInventory(inv);
    }

    private void openStacks(Player p, String key, int idx) {
        Section s = sections.get(key);
        if (s == null || idx < 0 || idx >= s.items.size()) {
            openMain(p);
            return;
        }
        Entry en = s.items.get(idx);
        int max = Math.max(1, en.item.getMaxStackSize());
        Inventory inv = Bukkit.createInventory(new StacksHolder(key, idx), 27,
                ChatColor.DARK_GRAY + "BUYING STACKS OF " + ChatColor.GRAY + itemName(en.item));
        for (int n = 1; n <= 9; n++) {
            ItemStack it = en.item.clone();
            it.setAmount(n);
            ItemMeta meta = it.getItemMeta();
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(ChatColor.GRAY + "Buy " + n + (n == 1 ? " stack" : " stacks") + " (" + (n * max) + " items)");
            lore.add(ChatColor.GRAY + "Price: " + ChatColor.GREEN + "$" + money(en.price * n * max));
            meta.setLore(lore);
            it.setItemMeta(meta);
            inv.setItem(8 + n, it);
        }
        inv.setItem(22, named(Material.RED_STAINED_GLASS_PANE, ChatColor.RED + "Back"));
        p.openInventory(inv);
    }

    // ---------- Click handling ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof MainHolder) && !(holder instanceof SectionHolder)
                && !(holder instanceof BuyHolder) && !(holder instanceof StacksHolder)) return;

        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) return;
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(top)) return;
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();

        if (holder instanceof MainHolder) {
            for (Map.Entry<String, Section> se : sections.entrySet()) {
                if (se.getValue().slot == slot) {
                    openSection(p, se.getKey(), 0);
                    return;
                }
            }
            return;
        }

        if (holder instanceof SectionHolder) {
            SectionHolder sh = (SectionHolder) holder;
            Section s = sections.get(sh.key);
            if (s == null) {
                p.closeInventory();
                return;
            }
            int pages = pageCount(s);
            int count = pageItemCount(s, sh.page);
            int base = (rowsFor(count) - 1) * 9;
            if (slot == base + 4) {
                openMain(p);
                return;
            }
            if (slot == base + 3 && sh.page > 0) {
                openSection(p, sh.key, sh.page - 1);
                return;
            }
            if (slot == base + 5 && sh.page < pages - 1) {
                openSection(p, sh.key, sh.page + 1);
                return;
            }
            for (int i = 0; i < count; i++) {
                if (gridSlot(i) == slot) {
                    openBuy(p, sh.key, sh.page * s.perPage + i);
                    return;
                }
            }
            return;
        }

        if (holder instanceof BuyHolder) {
            BuyHolder bh = (BuyHolder) holder;
            Section s = sections.get(bh.key);
            if (s == null || bh.idx >= s.items.size()) {
                p.closeInventory();
                return;
            }
            if (slot == 15) buy(p, bh.key, bh.idx, 1);
            else if (slot == 16) buy(p, bh.key, bh.idx, 10);
            else if (slot == 17) buy(p, bh.key, bh.idx, 64);
            else if (slot == 21) openSection(p, bh.key, bh.idx / s.perPage);
            else if (slot == 22) openStacks(p, bh.key, bh.idx);
            return;
        }

        StacksHolder st = (StacksHolder) holder;
        Section s = sections.get(st.key);
        if (s == null || st.idx >= s.items.size()) {
            p.closeInventory();
            return;
        }
        if (slot == 22) {
            openBuy(p, st.key, st.idx);
            return;
        }
        if (slot >= 9 && slot <= 17) {
            int n = slot - 8;
            int max = Math.max(1, s.items.get(st.idx).item.getMaxStackSize());
            buy(p, st.key, st.idx, n * max);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof MainHolder || holder instanceof SectionHolder
                || holder instanceof BuyHolder || holder instanceof StacksHolder) {
            e.setCancelled(true);
        }
    }

    private void buy(Player p, String key, int idx, int amount) {
        Section s = sections.get(key);
        if (s == null || idx < 0 || idx >= s.items.size()) {
            p.closeInventory();
            return;
        }
        Entry en = s.items.get(idx);
        double total = en.price * amount;
        if (!econ.has(p, total)) {
            p.sendMessage(ChatColor.RED + "You do not have enough money! Required: $" + money(total));
            return;
        }
        EconomyResponse r = econ.withdrawPlayer(p, total);
        if (!r.transactionSuccess()) {
            p.sendMessage(ChatColor.RED + "The transaction failed.");
            return;
        }

        ItemStack base = en.item.clone();
        int remaining = amount;
        int max = Math.max(1, base.getMaxStackSize());
        while (remaining > 0) {
            ItemStack give = base.clone();
            give.setAmount(Math.min(max, remaining));
            remaining -= give.getAmount();
            Map<Integer, ItemStack> left = p.getInventory().addItem(give);
            for (ItemStack l : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), l);
        }
        p.sendMessage(ChatColor.GREEN + "You bought " + amount + "x " + itemName(en.item) + " for $" + money(total) + "!");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    // ---------- Default setup ----------
    private Section addSection(String name, Material icon, int slot, int perPage) {
        Section s = new Section(name, new ItemStack(icon), slot, perPage);
        sections.put(name.toLowerCase(), s);
        return s;
    }

    private void fill(Section s, double def, String... specs) {
        for (String spec : specs) {
            String[] parts = spec.split(":");
            Material m = Material.matchMaterial(parts[0]);
            if (m == null || !m.isItem()) continue;
            double price = def;
            if (parts.length > 1) {
                try {
                    price = Double.parseDouble(parts[1]);
                } catch (NumberFormatException ignored) {
                }
            }
            s.items.add(new Entry(new ItemStack(m), price));
        }
    }

    private void gear(Section s, String mat, double price, String... enchants) {
        Material m = Material.matchMaterial(mat);
        if (m == null) return;
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        for (String spec : enchants) {
            String[] parts = spec.split(":");
            Enchantment en = ench(parts[0]);
            if (en != null) meta.addEnchant(en, Integer.parseInt(parts[1]), true);
        }
        it.setItemMeta(meta);
        s.items.add(new Entry(it, price));
    }

    private void book(Section s, String key, int level, double price) {
        Enchantment en = ench(key);
        if (en == null) return;
        ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) it.getItemMeta();
        meta.addStoredEnchant(en, level, true);
        it.setItemMeta(meta);
        s.items.add(new Entry(it, price));
    }

    private boolean blocksCandidate(Material m) {
        String n = m.name();
        if (n.startsWith("LEGACY_")) return false;
        if (!m.isBlock() || !m.isItem() || m.isAir()) return false;
        for (String bad : BLOCK_EXCLUDE) {
            if (n.contains(bad)) return false;
        }
        return true;
    }

    private void setupDefaults() {
        sections.clear();

        // BLOCKS - all blocks except nether, diamond, end, redstone and colored blocks
        Section blocks = addSection("Blocks", Material.GRASS_BLOCK, 10, 28);
        for (Material m : Material.values()) {
            if (blocksCandidate(m)) blocks.items.add(new Entry(new ItemStack(m), 15));
        }

        Section end = addSection("End", Material.END_STONE, 11, 28);
        fill(end, 100, "END_STONE", "END_STONE_BRICKS", "ENDER_CHEST", "ENDER_PEARL:150", "ENDER_EYE:200",
                "DRAGON_BREATH:300", "CHORUS_FRUIT", "SHULKER_SHELL:500", "PURPUR_BLOCK", "PURPUR_PILLAR",
                "END_ROD", "END_CRYSTAL:800", "SHULKER_BOX:1500");

        Section nether = addSection("Nether", Material.NETHER_WART_BLOCK, 12, 28);
        fill(nether, 60, "NETHERRACK", "NETHER_BRICKS", "NETHER_WART", "NETHER_WART_BLOCK", "SOUL_SAND", "SOUL_SOIL",
                "GLOWSTONE", "MAGMA_BLOCK", "BLACKSTONE", "BASALT", "CRIMSON_STEM", "WARPED_STEM",
                "CRIMSON_NYLIUM", "WARPED_NYLIUM", "CRIMSON_PLANKS", "WARPED_PLANKS", "SHROOMLIGHT",
                "BLAZE_ROD:150", "GHAST_TEAR:400", "QUARTZ", "QUARTZ_BLOCK", "RED_NETHER_BRICKS",
                "ANCIENT_DEBRIS:1000", "CRYING_OBSIDIAN:200");

        // GEAR
        Section gear = addSection("Gear", Material.TOTEM_OF_UNDYING, 13, 28);
        gear(gear, "DIAMOND_HELMET", 1500, "protection:4", "unbreaking:3", "mending:1", "respiration:3", "aqua_affinity:1");
        gear(gear, "DIAMOND_CHESTPLATE", 2400, "protection:4", "unbreaking:3", "mending:1");
        gear(gear, "DIAMOND_LEGGINGS", 2100, "protection:4", "unbreaking:3", "mending:1", "swift_sneak:3");
        gear(gear, "DIAMOND_BOOTS", 1200, "protection:4", "unbreaking:3", "mending:1", "feather_falling:4", "depth_strider:3");
        gear(gear, "NETHERITE_HELMET", 4000, "protection:4", "unbreaking:3", "mending:1", "respiration:3", "aqua_affinity:1");
        gear(gear, "NETHERITE_CHESTPLATE", 6000, "protection:4", "unbreaking:3", "mending:1");
        gear(gear, "NETHERITE_LEGGINGS", 5500, "protection:4", "unbreaking:3", "mending:1", "swift_sneak:3");
        gear(gear, "NETHERITE_BOOTS", 3500, "protection:4", "unbreaking:3", "mending:1", "feather_falling:4", "depth_strider:3");
        gear(gear, "DIAMOND_SWORD", 1800, "sharpness:5", "unbreaking:3", "mending:1", "looting:3", "fire_aspect:2", "sweeping_edge:3");
        gear(gear, "DIAMOND_AXE", 1900, "sharpness:5", "efficiency:5", "unbreaking:3", "mending:1");
        gear(gear, "DIAMOND_PICKAXE", 2000, "efficiency:5", "unbreaking:3", "mending:1", "fortune:3");
        gear(gear, "DIAMOND_PICKAXE", 2000, "efficiency:5", "unbreaking:3", "mending:1", "silk_touch:1");
        gear(gear, "DIAMOND_SHOVEL", 1000, "efficiency:5", "unbreaking:3", "mending:1");
        gear(gear, "DIAMOND_HOE", 800, "efficiency:5", "unbreaking:3", "mending:1");
        gear(gear, "BOW", 1500, "power:5", "unbreaking:3", "infinity:1", "flame:1", "punch:2");
        gear(gear, "CROSSBOW", 1500, "quick_charge:3", "unbreaking:3", "multishot:1");
        gear(gear, "TRIDENT", 5000, "loyalty:3", "impaling:5", "unbreaking:3", "mending:1");
        gear(gear, "SHIELD", 800, "unbreaking:3", "mending:1");
        gear(gear, "ELYTRA", 6000, "unbreaking:3", "mending:1");
        gear(gear, "FISHING_ROD", 700, "luck_of_the_sea:3", "lure:3", "unbreaking:3", "mending:1");
        fill(gear, 100, "TOTEM_OF_UNDYING:1500", "GOLDEN_APPLE:300", "ENCHANTED_GOLDEN_APPLE:2500",
                "ENDER_PEARL:150", "EXPERIENCE_BOTTLE:50", "ARROW:5", "FIREWORK_ROCKET:20", "WIND_CHARGE:30");

        Section farm = addSection("Farm", Material.SUGAR_CANE, 14, 28);
        fill(farm, 20, "SUGAR_CANE", "BAMBOO", "SWEET_BERRIES", "GLOW_BERRIES", "MELON_SLICE", "PUMPKIN", "MELON",
                "WHEAT", "WHEAT_SEEDS", "CARROT", "POTATO", "BEETROOT", "BEETROOT_SEEDS", "PUMPKIN_SEEDS",
                "MELON_SEEDS", "COCOA_BEANS", "CACTUS", "KELP", "DRIED_KELP_BLOCK", "SEA_PICKLE", "BONE",
                "BONE_MEAL", "HAY_BLOCK", "NETHER_WART", "APPLE");

        Section minerals = addSection("Minerals", Material.AMETHYST_SHARD, 15, 28);
        fill(minerals, 100, "COAL:20", "CHARCOAL:20", "IRON_INGOT:50", "GOLD_INGOT:80", "COPPER_INGOT:30",
                "LAPIS_LAZULI:30", "EMERALD:150", "DIAMOND:250", "NETHERITE_INGOT:1500", "NETHERITE_SCRAP:700",
                "AMETHYST_SHARD:40", "RAW_IRON:40", "RAW_GOLD:60", "RAW_COPPER:25", "COAL_BLOCK:180",
                "IRON_BLOCK:450", "GOLD_BLOCK:720", "COPPER_BLOCK:270", "LAPIS_BLOCK:270", "EMERALD_BLOCK:1350",
                "DIAMOND_BLOCK:2250", "NETHERITE_BLOCK:13500", "AMETHYST_BLOCK:160", "OBSIDIAN:100");

        Section food = addSection("Food", Material.COOKED_BEEF, 16, 28);
        fill(food, 20, "COOKED_BEEF", "COOKED_PORKCHOP", "COOKED_CHICKEN", "COOKED_MUTTON", "COOKED_RABBIT",
                "COOKED_SALMON", "COOKED_COD", "BREAD", "BAKED_POTATO", "GOLDEN_CARROT:60", "GOLDEN_APPLE:300",
                "ENCHANTED_GOLDEN_APPLE:2500", "PUMPKIN_PIE", "CAKE", "COOKIE", "MUSHROOM_STEW", "RABBIT_STEW",
                "BEETROOT_SOUP", "HONEY_BOTTLE", "APPLE");

        // COLORED BLOCKS - one page per type, 16 colors each
        Section colored = addSection("Colored_Blocks", Material.PINK_TERRACOTTA, 21, 16);
        String[] colors = {"WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
                "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};
        String[] kinds = {"TERRACOTTA", "GLAZED_TERRACOTTA", "CONCRETE_POWDER", "CONCRETE", "WOOL",
                "STAINED_GLASS", "STAINED_GLASS_PANE", "CARPET"};
        for (String kind : kinds) {
            for (String color : colors) {
                fill(colored, 40, color + "_" + kind);
            }
        }

        Section enchants = addSection("Enchants", Material.ENCHANTED_BOOK, 22, 28);
        String[] books = {"protection:4:600", "blast_protection:4:500", "fire_protection:4:400",
                "projectile_protection:4:400", "feather_falling:4:400", "respiration:3:400", "aqua_affinity:1:300",
                "thorns:3:500", "depth_strider:3:400", "frost_walker:2:500", "soul_speed:3:500", "swift_sneak:3:600",
                "sharpness:5:700", "smite:5:400", "bane_of_arthropods:5:400", "knockback:2:300", "fire_aspect:2:400",
                "looting:3:500", "sweeping_edge:3:400", "efficiency:5:600", "silk_touch:1:500", "unbreaking:3:600",
                "fortune:3:600", "power:5:600", "punch:2:300", "flame:1:300", "infinity:1:500",
                "luck_of_the_sea:3:400", "lure:3:400", "mending:1:1000", "loyalty:3:400", "riptide:3:400",
                "channeling:1:400", "impaling:5:500", "quick_charge:3:400", "multishot:1:400", "piercing:4:400"};
        for (String b : books) {
            String[] parts = b.split(":");
            book(enchants, parts[0], Integer.parseInt(parts[1]), Double.parseDouble(parts[2]));
        }

        Section redstone = addSection("Redstone", Material.REDSTONE, 23, 28);
        fill(redstone, 50, "REDSTONE:20", "REDSTONE_TORCH", "REPEATER", "COMPARATOR", "REDSTONE_BLOCK:180",
                "REDSTONE_LAMP", "PISTON", "STICKY_PISTON", "OBSERVER", "DISPENSER", "DROPPER", "HOPPER",
                "LEVER", "STONE_BUTTON", "STONE_PRESSURE_PLATE", "TNT:200", "TARGET", "DAYLIGHT_DETECTOR",
                "TRIPWIRE_HOOK", "NOTE_BLOCK", "RAIL", "POWERED_RAIL", "DETECTOR_RAIL", "ACTIVATOR_RAIL",
                "SLIME_BLOCK", "HONEY_BLOCK", "CRAFTER:200", "LIGHTNING_ROD");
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
                p.sendMessage(ChatColor.RED + "Usage: /shop addsection <name> [slot] (hold the item to use as the icon)");
                return true;
            }
            String name = args[1];
            if (!name.matches("[A-Za-z0-9_\\-]+")) {
                p.sendMessage(ChatColor.RED + "Only letters, numbers, _ and - are allowed in the name (use _ for spaces).");
                return true;
            }
            if (sections.containsKey(name.toLowerCase())) {
                p.sendMessage(ChatColor.RED + "A section with that name already exists.");
                return true;
            }
            int slot = -1;
            if (args.length >= 3) {
                try {
                    slot = Integer.parseInt(args[2]);
                } catch (NumberFormatException ex) {
                    p.sendMessage(ChatColor.RED + "Invalid slot!");
                    return true;
                }
                if (slot < 0 || slot >= MAIN_SIZE) {
                    p.sendMessage(ChatColor.RED + "Slot must be between 0 and " + (MAIN_SIZE - 1) + ".");
                    return true;
                }
            } else {
                for (int c : MAIN_ORDER) {
                    if (!slotTaken(c)) {
                        slot = c;
                        break;
                    }
                }
            }
            if (slot == -1 || slotTaken(slot)) {
                p.sendMessage(ChatColor.RED + "That slot is taken or there is no free slot in the main menu.");
                return true;
            }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand == null || hand.getType() == Material.AIR) {
                p.sendMessage(ChatColor.RED + "Hold the item you want to use as the section icon!");
                return true;
            }
            ItemStack icon = hand.clone();
            icon.setAmount(1);
            sections.put(name.toLowerCase(), new Section(name, icon, slot, 28));
            save();
            p.sendMessage(ChatColor.GREEN + "Section " + name + " created (main menu slot " + slot + ").");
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
            ItemStack toAdd = hand.clone();
            toAdd.setAmount(1);
            s.items.add(new Entry(toAdd, price));
            save();
            int page = (s.items.size() - 1) / s.perPage + 1;
            p.sendMessage(ChatColor.GREEN + "Added to " + pretty(s.name) + " (page " + page + ") for $" + money(price));
            return true;
        }

        if (sub.equals("removeitem")) {
            if (args.length < 3) {
                p.sendMessage(ChatColor.RED + "Usage: /shop removeitem <section> <material>");
                return true;
            }
            Section s = sections.get(args[1].toLowerCase());
            if (s == null) {
                p.sendMessage(ChatColor.RED + "That section does not exist.");
                return true;
            }
            Material mat = Material.matchMaterial(args[2]);
            if (mat == null) {
                p.sendMessage(ChatColor.RED + "Unknown material: " + args[2]);
                return true;
            }
            int found = -1;
            for (int i = 0; i < s.items.size(); i++) {
                if (s.items.get(i).item.getType() == mat) {
                    found = i;
                    break;
                }
            }
            if (found == -1) {
                p.sendMessage(ChatColor.RED + "That item is not in this section.");
                return true;
            }
            s.items.remove(found);
            save();
            p.sendMessage(ChatColor.GREEN + "Removed " + nice(mat) + " from " + pretty(s.name) + ".");
            return true;
        }

        if (sub.equals("setprice")) {
            if (args.length < 3) {
                p.sendMessage(ChatColor.RED + "Usage: /shop setprice <section> <price> [material]");
                return true;
            }
            Section s = sections.get(args[1].toLowerCase());
            if (s == null) {
                p.sendMessage(ChatColor.RED + "That section does not exist.");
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
            Material mat = null;
            if (args.length >= 4) {
                mat = Material.matchMaterial(args[3]);
                if (mat == null) {
                    p.sendMessage(ChatColor.RED + "Unknown material: " + args[3]);
                    return true;
                }
            }
            int changed = 0;
            for (Entry en : s.items) {
                if (mat == null || en.item.getType() == mat) {
                    en.price = price;
                    changed++;
                }
            }
            save();
            p.sendMessage(ChatColor.GREEN + "Updated the price of " + changed + " item(s) to $" + money(price) + ".");
            return true;
        }

        if (sub.equals("setup")) {
            if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
                p.sendMessage(ChatColor.RED + "This DELETES all sections and rebuilds the default shop.");
                p.sendMessage(ChatColor.YELLOW + "Type /shop setup confirm to continue.");
                return true;
            }
            setupDefaults();
            save();
            p.sendMessage(ChatColor.GREEN + "Default shop rebuilt.");
            return true;
        }

        if (sub.equals("reload")) {
            data = YamlConfiguration.loadConfiguration(dataFile);
            load();
            p.sendMessage(ChatColor.GREEN + "Shop data reloaded.");
            return true;
        }

        p.sendMessage(ChatColor.RED + "Usage: /shop [addsection | removesection | addhanditem | removeitem | setprice | setup | reload]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("rolixshop.admin")) return out;
        if (args.length == 1) {
            for (String s : new String[]{"open", "addsection", "removesection", "addhanditem", "removeitem", "setprice", "setup", "reload"}) {
                if (s.startsWith(args[0].toLowerCase())) out.add(s);
            }
        } else if (args.length == 2) {
            String a = args[0].toLowerCase();
            if (a.equals("removesection") || a.equals("addhanditem") || a.equals("removeitem") || a.equals("setprice")) {
                for (Section s : sections.values()) {
                    if (s.name.toLowerCase().startsWith(args[1].toLowerCase())) out.add(s.name);
                }
            } else if (a.equals("setup")) {
                out.add("confirm");
            }
        } else if ((args.length == 3 && args[0].equalsIgnoreCase("removeitem"))
                || (args.length == 4 && args[0].equalsIgnoreCase("setprice"))) {
            Section s = sections.get(args[1].toLowerCase());
            String prefix = args[args.length - 1].toLowerCase();
            if (s != null) {
                Set<String> names = new LinkedHashSet<>();
                for (Entry en : s.items) {
                    String n = en.item.getType().name().toLowerCase();
                    if (n.startsWith(prefix)) names.add(n);
                    if (names.size() >= 50) break;
                }
                out.addAll(names);
            }
        }
        return out;
    }
}
