package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.yedili.towny.Model.Resident;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /shop magazasi: esyalar shop.yml'den, bloklar ve buyu kitaplari otomatik uretilir. */
final class ShopManager {
    enum Cat { YEMEK, SAVAS, DEPOLAMA, YAPI, DOGA, CAM, SUS, REDSTONE }

    record Entry(String id, ItemStack item, long price, Cat cat) { }

    private final YediliTowny pl;
    final Map<String, Entry> byId = new LinkedHashMap<>();
    final Map<Cat, List<Entry>> byCat = new EnumMap<>(Cat.class);
    int maxQty = 2304;

    ShopManager(YediliTowny pl) { this.pl = pl; }

    void load() {
        byId.clear();
        byCat.clear();
        for (Cat c : Cat.values()) byCat.put(c, new ArrayList<>());
        File f = new File(pl.getDataFolder(), "shop.yml");
        if (!f.exists()) pl.saveResource("shop.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        maxQty = Math.max(1, y.getInt("maks-adet", 2304));

        // ---- yemek
        ConfigurationSection food = y.getConfigurationSection("yemek");
        if (food != null) for (String k : food.getKeys(false)) plain(k, food.getLong(k), Cat.YEMEK);

        // ---- savas
        ConfigurationSection w = y.getConfigurationSection("savas");
        if (w != null) {
            ConfigurationSection tiers = w.getConfigurationSection("tierler"), parts = w.getConfigurationSection("parcalar");
            if (tiers != null && parts != null) {
                for (String part : parts.getKeys(false)) {
                    for (String tier : tiers.getKeys(false)) {
                        plain(tier + "_" + part, tiers.getLong(tier) * parts.getLong(part), Cat.SAVAS);
                    }
                }
            }
            ConfigurationSection misc = w.getConfigurationSection("esyalar");
            if (misc != null) for (String k : misc.getKeys(false)) plain(k, misc.getLong(k), Cat.SAVAS);
            ConfigurationSection pots = w.getConfigurationSection("iksirler");
            if (pots != null) for (String k : pots.getKeys(false)) potion(k, pots.getLong(k));
            ConfigurationSection bk = w.getConfigurationSection("buyu");
            if (bk != null && bk.getBoolean("aktif", true)) books(bk);
        }

        // ---- depolama (sandik, varil, ender sandigi, shulker kutulari, bundle)
        ConfigurationSection dep = y.getConfigurationSection("depolama");
        long shulker = dep == null ? 600 : dep.getLong("shulker-kutusu", 600);
        long bundle = dep == null ? 40 : dep.getLong("bundle", 40);
        long copper = dep == null ? 80 : dep.getLong("bakir-sandik", 80);
        if (dep != null) for (String k : dep.getKeys(false)) {
            if (k.equals("shulker-kutusu") || k.equals("bundle") || k.equals("bakir-sandik")) continue;
            plain(k, dep.getLong(k), Cat.DEPOLAMA);
        }
        for (Material m : Material.values()) {
            try {
                if (m.isLegacy() || m.isAir() || !m.isItem()) continue;
                String n = m.name();
                if (n.endsWith("SHULKER_BOX")) add(n, new ItemStack(m), shulker, Cat.DEPOLAMA);
                else if (n.endsWith("BUNDLE")) add(n, new ItemStack(m), bundle, Cat.DEPOLAMA);
                else if (n.contains("COPPER_CHEST")) add(n, new ItemStack(m), copper, Cat.DEPOLAMA);
            } catch (Throwable ignored) { }
        }

        // ---- bloklar
        ConfigurationSection b = y.getConfigurationSection("bloklar");
        long def = b == null ? 3 : b.getLong("varsayilan", 3);
        List<String> banned = b == null ? List.of() : b.getStringList("yasakli");
        ConfigurationSection rules = b == null ? null : b.getConfigurationSection("kurallar");
        ConfigurationSection special = b == null ? null : b.getConfigurationSection("ozel");
        for (Material m : Material.values()) {
            try {
                if (m.isLegacy() || m.isAir() || !m.isItem() || !m.isBlock()) continue;
                String n = m.name();
                boolean skip = false;
                for (String bad : banned) if (n.contains(bad)) { skip = true; break; }
                if (skip) continue;
                long price = def;
                if (rules != null) {
                    for (String key : rules.getKeys(false)) if (n.contains(key)) { price = rules.getLong(key); break; }
                }
                if (special != null && special.contains(n)) price = special.getLong(n);
                add(n, new ItemStack(m), price, blockCat(n));
            } catch (Throwable ignored) { }
        }
        ConfigurationSection extra = b == null ? null : b.getConfigurationSection("ek-esyalar");
        if (extra != null) for (String k : extra.getKeys(false)) plain(k, extra.getLong(k), Cat.SUS);

        int total = byId.size();
        pl.getLogger().info("Magaza yuklendi: " + total + " urun (yemek " + byCat.get(Cat.YEMEK).size() + ", savas " + byCat.get(Cat.SAVAS).size()
                + ", depolama " + byCat.get(Cat.DEPOLAMA).size() + ").");
    }

    private static final java.util.Set<String> BANNED = java.util.Set.of("TNT", "TNT_MINECART", "END_CRYSTAL", "RESPAWN_ANCHOR");

    private void add(String id, ItemStack it, long price, Cat cat) {
        if (price <= 0 || byId.containsKey(id)) return;
        if (BANNED.contains(id.toUpperCase(Locale.ROOT)) || pl.getConfig().getStringList("magaza.yasakli-esyalar").stream().anyMatch(x -> x.equalsIgnoreCase(id))) return;
        Entry e = new Entry(id, it, price, cat);
        byId.put(id, e);
        byCat.get(cat).add(e);
    }

    private void plain(String name, long price, Cat cat) {
        Material m = Material.getMaterial(name.toUpperCase(Locale.ROOT));
        if (m == null || m.isLegacy() || m.isAir() || !m.isItem()) return;
        add(m.name(), new ItemStack(m), price, cat);
    }

    private static Cat blockCat(String n) {
        if (has(n, "REDSTONE", "PISTON", "OBSERVER", "DISPENSER", "DROPPER", "HOPPER", "COMPARATOR", "REPEATER", "LEVER", "BUTTON",
                "PRESSURE_PLATE", "TRIPWIRE", "TARGET", "DAYLIGHT", "LIGHTNING_ROD", "SCULK_SENSOR", "SCULK_SHRIEKER", "NOTE_BLOCK",
                "JUKEBOX", "TNT", "RAIL", "SLIME_BLOCK", "HONEY_BLOCK", "CRAFTER", "COPPER_BULB", "LECTERN")) return Cat.REDSTONE;
        if (has(n, "GLASS", "CONCRETE", "TERRACOTTA", "WOOL", "CARPET", "TINTED")) return Cat.CAM;
        if (n.endsWith("_BED") || has(n, "BANNER", "CANDLE", "_HEAD", "SKULL", "LANTERN", "TORCH", "FLOWER_POT", "DECORATED_POT", "BOOKSHELF",
                "CAMPFIRE", "LADDER", "_SIGN", "FRAME", "BELL", "CRAFTING_TABLE", "ANVIL", "ENCHANTING_TABLE", "GRINDSTONE", "LOOM",
                "STONECUTTER", "SMITHING", "CARTOGRAPHY", "FLETCHING", "COMPOSTER", "CAULDRON", "BEACON", "END_ROD", "SEA_LANTERN",
                "GLOWSTONE", "SHROOMLIGHT", "FROGLIGHT", "SHULKER_BOX", "ENDER_CHEST", "CHEST", "BARREL", "FURNACE", "SMOKER",
                "BREWING", "CONDUIT", "CHAIN", "LIGHTNING", "RESPAWN", "LODESTONE", "OBSIDIAN", "COBWEB", "HANGING_ROOTS")) return Cat.SUS;
        if (n.endsWith("_ORE") || has(n, "LOG", "STEM", "HYPHAE", "LEAVES", "SAPLING", "DIRT", "GRASS", "PODZOL", "MYCELIUM", "SAND",
                "GRAVEL", "CLAY", "MUD", "SNOW", "ICE", "ANCIENT_DEBRIS", "NETHERRACK", "END_STONE", "SOUL_", "MOSS", "AZALEA", "VINE",
                "KELP", "SEAGRASS", "CORAL", "MUSHROOM", "FERN", "BAMBOO", "CACTUS", "SUGAR_CANE", "PUMPKIN", "MELON", "HAY_BLOCK",
                "DANDELION", "POPPY", "ORCHID", "ALLIUM", "AZURE", "TULIP", "DAISY", "CORNFLOWER", "LILY", "WITHER_ROSE", "SUNFLOWER",
                "LILAC", "ROSE_BUSH", "PEONY", "TORCHFLOWER", "PITCHER", "SPONGE", "AMETHYST", "DRIPSTONE", "CALCITE", "WARPED_WART",
                "NETHER_WART", "SPORE", "PETALS", "FLOWER", "BUD", "GLOW_LICHEN", "SCULK", "FROGSPAWN", "TURTLE_EGG", "SNIFFER_EGG",
                "BEE_NEST", "BEEHIVE", "COBBLED", "RAW_", "COAL_BLOCK", "BONE_BLOCK", "DRIED_KELP", "TALL_GRASS", "DEAD_BUSH", "SHORT_GRASS")) return Cat.DOGA;
        return Cat.YAPI;
    }

    private static boolean has(String n, String... keys) {
        for (String k : keys) if (n.contains(k)) return true;
        return false;
    }

    // ------------------------------------------------------------------ iksirler / buyu kitaplari (surum bagimsiz: Registry uzerinden)
    private void potion(String spec, long price) {
        try {
            String[] p = spec.split(":", 2);
            if (p.length != 2) return;
            Material mat = switch (p[0].toLowerCase(Locale.ROOT)) {
                case "potion" -> Material.POTION;
                case "splash" -> Material.SPLASH_POTION;
                case "lingering" -> Material.LINGERING_POTION;
                case "arrow" -> Material.TIPPED_ARROW;
                default -> null;
            };
            if (mat == null) return;
            PotionType type = Registry.POTION.get(NamespacedKey.minecraft(p[1].toLowerCase(Locale.ROOT)));
            if (type == null) return;
            ItemStack it = new ItemStack(mat);
            PotionMeta meta = (PotionMeta) it.getItemMeta();
            meta.setBasePotionType(type);
            it.setItemMeta(meta);
            add("iksir:" + spec.toLowerCase(Locale.ROOT), it, price, Cat.SAVAS);
        } catch (Throwable t) {
            pl.getLogger().warning("Iksir atlandi (" + spec + "): " + t);
        }
    }

    private void books(ConfigurationSection bk) {
        try {
            long base = bk.getLong("baz-fiyat", 150), treasureMul = bk.getLong("hazine-carpani", 6), curse = bk.getLong("lanet-fiyat", 40);
            List<String> treasure = bk.getStringList("hazine-buyuler");
            for (Enchantment en : Registry.ENCHANTMENT) {
                String key = en.getKey().getKey();
                int lvl = Math.max(1, en.getMaxLevel());
                long price = key.contains("curse") ? curse : base * lvl * (treasure.contains(key) ? treasureMul : 1);
                ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
                EnchantmentStorageMeta meta = (EnchantmentStorageMeta) it.getItemMeta();
                meta.addStoredEnchant(en, lvl, true);
                it.setItemMeta(meta);
                add("buyu:" + key, it, price, Cat.SAVAS);
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Buyu kitaplari eklenemedi: " + t);
        }
    }

    // ------------------------------------------------------------------ satin alma
    int capacity(Player p, ItemStack tpl) {
        int max = Math.max(1, tpl.getMaxStackSize()), cap = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it == null || it.getType().isAir()) cap += max;
            else if (it.isSimilar(tpl)) cap += Math.max(0, max - it.getAmount());
        }
        return cap;
    }

    boolean buy(Player p, Entry e, int qty) {
        if (qty < 1 || qty > maxQty) return false;
        Resident r = pl.towns.res(p);
        long total = e.price() * qty;
        int cap = capacity(p, e.item());
        if (cap < qty) { pl.msg.send(p, "magaza.envanter-dolu", "yer", String.valueOf(cap)); return false; }
        if (!pl.eco.take(r, total)) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", pl.eco.fmt(total)); return false; }
        int left = qty, max = Math.max(1, e.item().getMaxStackSize());
        while (left > 0) {
            ItemStack s = e.item().clone();
            s.setAmount(Math.min(max, left));
            left -= s.getAmount();
            for (ItemStack rest : p.getInventory().addItem(s).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
        Component line = Messages.c(pl.msg.prefix + pl.msg.raw("magaza.satin-alindi-bas", "adet", String.valueOf(qty)))
                .append(e.item().displayName())
                .append(Messages.c(pl.msg.raw("magaza.satin-alindi-son", "toplam", pl.eco.fmt(total))));
        p.sendMessage(line);
        return true;
    }
}
