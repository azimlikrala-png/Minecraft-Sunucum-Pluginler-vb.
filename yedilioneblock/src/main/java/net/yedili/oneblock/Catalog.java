package net.yedili.oneblock;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.StonecuttingRecipe;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Tum esyalarin fiyatlari ve kategorileri. */
final class Catalog {
    static final class Entry {
        final String id;
        final ItemStack stack;
        final double buy;
        final double sell;
        final String cat;
        final String search;

        Entry(String id, ItemStack stack, double buy, double sell, String cat, String search) {
            this.id = id;
            this.stack = stack;
            this.buy = buy;
            this.sell = sell;
            this.cat = cat;
            this.search = search;
        }
    }

    static final String BLOK = "Bloklar", DEKOR = "Dekorasyon", SAVAS = "Savaş", YEMEK = "Yemek",
            BUYU = "Büyüler", ALET = "Aletler", REDSTONE = "Redstone", MALZEME = "Malzemeler";
    static final List<String> CATS = List.of(BLOK, DEKOR, SAVAS, YEMEK, BUYU, ALET, REDSTONE, MALZEME);

    private final YediliOneBlock pl;
    private final double ratio;
    final Map<String, List<Entry>> byCat = new LinkedHashMap<>();
    final List<Entry> all = new ArrayList<>();
    private final Map<Material, Double> cache = new HashMap<>();
    private final Set<Material> visiting = new HashSet<>();
    private final Map<Material, List<Recipe>> recipes = new HashMap<>();
    private final Map<String, Double> explicit = new HashMap<>();
    private final Map<String, Double> override = new HashMap<>();
    private final Map<String, Entry> bookById = new HashMap<>();
    private final Map<Material, Entry> matEntry = new HashMap<>();

    private static final String TABLE =
            "DIRT:2,GRASS_BLOCK:4,COBBLESTONE:3,STONE:4,SAND:3,RED_SAND:4,GRAVEL:3,CLAY_BALL:6,NETHERRACK:2,SOUL_SAND:8,SOUL_SOIL:8,"
            + "END_STONE:8,OBSIDIAN:120,CRYING_OBSIDIAN:300,DEEPSLATE:5,COBBLED_DEEPSLATE:5,TUFF:4,CALCITE:10,DRIPSTONE_BLOCK:8,"
            + "POINTED_DRIPSTONE:10,GRANITE:4,DIORITE:4,ANDESITE:4,BASALT:5,BLACKSTONE:6,MAGMA_BLOCK:20,ICE:10,PACKED_ICE:25,BLUE_ICE:150,"
            + "SNOW_BLOCK:6,SNOWBALL:2,MUD:4,MOSS_BLOCK:15,SPONGE:500,WET_SPONGE:500,PRISMARINE_SHARD:40,PRISMARINE_CRYSTALS:50,"
            + "COAL:25,CHARCOAL:20,RAW_IRON:50,RAW_GOLD:100,RAW_COPPER:20,IRON_INGOT:60,GOLD_INGOT:120,COPPER_INGOT:25,IRON_NUGGET:7,"
            + "GOLD_NUGGET:14,DIAMOND:800,EMERALD:400,LAPIS_LAZULI:30,REDSTONE:20,QUARTZ:40,AMETHYST_SHARD:30,NETHERITE_SCRAP:3000,"
            + "NETHERITE_INGOT:12000,ANCIENT_DEBRIS:3500,GLOWSTONE_DUST:30,GUNPOWDER:40,BLAZE_ROD:150,BLAZE_POWDER:80,ENDER_PEARL:150,"
            + "ENDER_EYE:250,GHAST_TEAR:400,NETHER_STAR:25000,SHULKER_SHELL:2500,DRAGON_EGG:100000,DRAGON_BREATH:1500,ECHO_SHARD:1500,"
            + "HEART_OF_THE_SEA:6000,NAUTILUS_SHELL:500,TOTEM_OF_UNDYING:5000,ELYTRA:30000,MACE:20000,TRIDENT:8000,WIND_CHARGE:60,"
            + "BREEZE_ROD:120,HEAVY_CORE:8000,STICK:1,STRING:8,FEATHER:6,LEATHER:20,RABBIT_HIDE:8,RABBIT_FOOT:120,SLIME_BALL:40,BONE:12,"
            + "SPIDER_EYE:20,ROTTEN_FLESH:4,ARROW:8,FLINT:6,EGG:6,INK_SAC:20,GLOW_INK_SAC:60,PHANTOM_MEMBRANE:150,SCUTE:200,"
            + "ARMADILLO_SCUTE:200,TURTLE_SCUTE:200,HONEYCOMB:30,HONEY_BOTTLE:40,SUGAR_CANE:8,BAMBOO:4,CACTUS:8,KELP:4,SEAGRASS:3,VINE:5,"
            + "LILY_PAD:15,WHEAT:12,WHEAT_SEEDS:3,BEETROOT_SEEDS:3,MELON_SEEDS:4,PUMPKIN_SEEDS:4,POTATO:10,CARROT:10,BEETROOT:10,APPLE:15,"
            + "MELON_SLICE:3,MELON:25,PUMPKIN:20,COCOA_BEANS:10,SWEET_BERRIES:6,GLOW_BERRIES:8,BROWN_MUSHROOM:12,RED_MUSHROOM:12,"
            + "CRIMSON_FUNGUS:20,WARPED_FUNGUS:20,NETHER_WART:25,CHORUS_FRUIT:30,BEEF:30,PORKCHOP:30,CHICKEN:25,MUTTON:25,RABBIT:25,COD:20,"
            + "SALMON:25,TROPICAL_FISH:40,PUFFERFISH:60,COOKED_BEEF:50,COOKED_PORKCHOP:50,COOKED_CHICKEN:40,COOKED_MUTTON:40,COOKED_RABBIT:40,"
            + "COOKED_COD:35,COOKED_SALMON:40,BAKED_POTATO:18,DRIED_KELP:6,GOLDEN_APPLE:1200,ENCHANTED_GOLDEN_APPLE:20000,"
            + "WATER_BUCKET:220,LAVA_BUCKET:300,MILK_BUCKET:250,POWDER_SNOW_BUCKET:250,EXPERIENCE_BOTTLE:500,SADDLE:1500,NAME_TAG:800,"
            + "WITHER_SKELETON_SKULL:3000,DRAGON_HEAD:5000,SCULK:15,SCULK_CATALYST:400,SCULK_SHRIEKER:400,SCULK_SENSOR:200,TURTLE_EGG:300,"
            + "SNIFFER_EGG:1500,TORCHFLOWER_SEEDS:50,PITCHER_POD:50,FIREWORK_STAR:60,GLOW_LICHEN:10,TNT:150,END_CRYSTAL:900,"
            + "DEAD_BUSH:5,FERN:4,SHORT_GRASS:3,TALL_GRASS:4,LARGE_FERN:5,AZALEA:20,FLOWERING_AZALEA:25,MOSS_CARPET:8,PALE_MOSS_BLOCK:20,"
            + "BEE_NEST:200,BEEHIVE:150,CAKE:150,PUMPKIN_PIE:60,COOKIE:15,SUSPICIOUS_STEW:80,MUSHROOM_STEW:50,RABBIT_STEW:90,BEETROOT_SOUP:50";

    private static final Object[][] SUFFIX = {
            {"_LOG", 8}, {"_STEM", 8}, {"_WOOD", 8}, {"_HYPHAE", 8}, {"_LEAVES", 3}, {"_SAPLING", 15}, {"_WOOL", 12},
            {"_DYE", 8}, {"_ORE", 90}, {"MUSIC_DISC", 2000}, {"_POTTERY_SHERD", 500}, {"_SMITHING_TEMPLATE", 3000},
            {"_BANNER_PATTERN", 500}, {"_HEAD", 1500}, {"_SKULL", 1500}, {"_CORAL_BLOCK", 20}, {"_CORAL", 20},
            {"_CORAL_FAN", 20}, {"_PETALS", 10}, {"_FROGLIGHT", 150}
    };

    Catalog(YediliOneBlock pl) {
        this.pl = pl;
        this.ratio = pl.getConfig().getDouble("satis-orani", 0.4);
        for (String s : TABLE.split(",")) {
            String[] a = s.split(":");
            explicit.put(a[0], Double.parseDouble(a[1]));
        }
        ConfigurationSection fs = pl.getConfig().getConfigurationSection("fiyatlar");
        if (fs != null) for (String k : fs.getKeys(false)) override.put(k.toUpperCase(Locale.ROOT), fs.getDouble(k));
        try {
            for (Iterator<Recipe> it = Bukkit.recipeIterator(); it.hasNext(); ) {
                Recipe r = it.next();
                try {
                    recipes.computeIfAbsent(r.getResult().getType(), k -> new ArrayList<>()).add(r);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        for (String c : CATS) byCat.put(c, new ArrayList<>());
        build();
    }

    // ---------- fiyat hesabi ----------

    private double price(Material m) {
        Double c = cache.get(m);
        if (c != null) return c;
        if (!visiting.add(m)) return -1;
        double p;
        try {
            p = compute(m);
        } finally {
            visiting.remove(m);
        }
        if (p >= 0) cache.put(m, p);
        return p;
    }

    private double compute(Material m) {
        String n = m.name();
        Double o = override.get(n);
        if (o != null) return o;
        Double e = explicit.get(n);
        if (e != null) return e;
        if (n.startsWith("NETHERITE_") && !n.endsWith("_INGOT") && !n.endsWith("_SCRAP") && !n.endsWith("_BLOCK")
                && !n.endsWith("_UPGRADE_SMITHING_TEMPLATE")) {
            Material d = Material.matchMaterial("DIAMOND_" + n.substring(10));
            if (d != null) {
                double dp = price(d);
                if (dp >= 0) return dp + explicit.get("NETHERITE_INGOT");
            }
        }
        for (String pre : new String[]{"EXPOSED_", "WEATHERED_", "OXIDIZED_"}) {
            if (n.startsWith(pre)) {
                Material b = Material.matchMaterial(n.substring(pre.length()));
                if (b != null) {
                    double bp = price(b);
                    if (bp >= 0) return bp;
                }
            }
        }
        for (Object[] s : SUFFIX) {
            if (n.endsWith((String) s[0]) || (n.contains((String) s[0]) && ((String) s[0]).startsWith("MUSIC")))
                return ((Number) s[1]).doubleValue();
        }
        List<Recipe> rl = recipes.get(m);
        double best = -1;
        if (rl != null) {
            for (Recipe r : rl) {
                double v = recipeCost(r);
                if (v > 0 && (best < 0 || v < best)) best = v;
            }
        }
        return best;
    }

    private List<Material> choice(RecipeChoice c) {
        List<Material> out = new ArrayList<>();
        if (c instanceof RecipeChoice.MaterialChoice mc) {
            out.addAll(mc.getChoices());
        } else if (c instanceof RecipeChoice.ExactChoice ec) {
            for (ItemStack s : ec.getChoices()) out.add(s.getType());
        }
        return out;
    }

    private double recipeCost(Recipe r) {
        List<List<Material>> ings = new ArrayList<>();
        double mult = 1.15;
        int amt = Math.max(1, r.getResult().getAmount());
        if (r instanceof ShapedRecipe sr) {
            for (RecipeChoice c : sr.getChoiceMap().values()) if (c != null) ings.add(choice(c));
        } else if (r instanceof ShapelessRecipe sl) {
            for (RecipeChoice c : sl.getChoiceList()) if (c != null) ings.add(choice(c));
        } else if (r instanceof CookingRecipe<?> cr) {
            ings.add(choice(cr.getInputChoice()));
            mult = 1.3;
        } else if (r instanceof StonecuttingRecipe st) {
            ings.add(choice(st.getInputChoice()));
            mult = 1.1;
        } else {
            return -1;
        }
        if (ings.isEmpty()) return -1;
        double sum = 0;
        for (List<Material> opts : ings) {
            double min = -1;
            for (Material o : opts) {
                double p = price(o);
                if (p >= 0 && (min < 0 || p < min)) min = p;
            }
            if (min < 0) return -1;
            sum += min;
        }
        return sum * mult / amt;
    }

    private static double tidy(double p) {
        if (p < 1) p = 1;
        return p >= 10 ? Math.round(p) : Math.round(p * 100.0) / 100.0;
    }

    double buyPrice(Material m) {
        double p = price(m);
        if (p < 0) p = 10;
        return tidy(p);
    }

    // ---------- katalog ----------

    private static boolean skip(Material m) {
        if (m.isLegacy() || m.isAir() || !m.isItem()) return true;
        String n = m.name();
        if (n.endsWith("_SPAWN_EGG") || n.contains("COMMAND_BLOCK") || n.startsWith("TEST_")) return true;
        switch (n) {
            case "BEDROCK", "BARRIER", "STRUCTURE_VOID", "STRUCTURE_BLOCK", "JIGSAW", "DEBUG_STICK", "LIGHT", "SPAWNER",
                 "TRIAL_SPAWNER", "VAULT", "REINFORCED_DEEPSLATE", "END_PORTAL_FRAME", "KNOWLEDGE_BOOK", "PETRIFIED_OAK_SLAB",
                 "FARMLAND", "BUDDING_AMETHYST", "CHORUS_PLANT", "PLAYER_HEAD", "WRITTEN_BOOK", "FILLED_MAP", "POTION",
                 "SPLASH_POTION", "LINGERING_POTION", "TIPPED_ARROW", "ENCHANTED_BOOK", "END_PORTAL", "NETHER_PORTAL",
                 "BUNDLE_PLACEHOLDER", "OMINOUS_BOTTLE" -> {
                return true;
            }
            default -> {
            }
        }
        return n.startsWith("INFESTED_");
    }

    private static boolean has(String n, String... parts) {
        for (String p : parts) if (n.contains(p)) return true;
        return false;
    }

    private static boolean ends(String n, String... parts) {
        for (String p : parts) if (n.endsWith(p)) return true;
        return false;
    }

    static String classify(Material m) {
        String n = m.name();
        if (ends(n, "_SWORD", "_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS", "_HORSE_ARMOR", "_SPEAR") || n.equals("WOLF_ARMOR")
                || n.equals("TURTLE_HELMET")) return SAVAS;
        switch (n) {
            case "BOW", "CROSSBOW", "TRIDENT", "MACE", "SHIELD", "ARROW", "SPECTRAL_ARROW", "TOTEM_OF_UNDYING", "ENDER_PEARL",
                 "WIND_CHARGE", "FIRE_CHARGE", "TNT", "END_CRYSTAL", "ELYTRA", "FIREWORK_ROCKET", "TNT_MINECART", "SNOWBALL",
                 "EGG" -> {
                return SAVAS;
            }
            default -> {
            }
        }
        if (m.isEdible() || n.equals("CAKE") || n.equals("GOLDEN_APPLE") || n.equals("ENCHANTED_GOLDEN_APPLE")
                || n.equals("MILK_BUCKET") || n.equals("HONEY_BOTTLE") || n.equals("SUSPICIOUS_STEW")) return YEMEK;
        if (ends(n, "_PICKAXE", "_AXE", "_SHOVEL", "_HOE", "_BUCKET", "_BOAT", "_RAFT")
                || has(n, "MINECART", "COMPASS", "SPYGLASS")
                || n.equals("SHEARS") || n.equals("FISHING_ROD") || n.equals("FLINT_AND_STEEL") || n.equals("CLOCK")
                || n.equals("BRUSH") || n.equals("LEAD") || n.equals("NAME_TAG") || n.equals("SADDLE")
                || n.equals("CARROT_ON_A_STICK") || n.equals("WARPED_FUNGUS_ON_A_STICK") || n.equals("ENDER_EYE")
                || n.equals("MAP") || n.equals("BUNDLE") || n.equals("EXPERIENCE_BOTTLE")) return ALET;
        if (has(n, "REDSTONE", "PISTON", "REPEATER", "COMPARATOR", "OBSERVER", "HOPPER", "DROPPER", "DISPENSER", "LEVER",
                "TRIPWIRE", "DAYLIGHT_DETECTOR", "LIGHTNING_ROD", "RAIL", "NOTE_BLOCK", "SCULK_SENSOR", "SLIME_BLOCK",
                "HONEY_BLOCK", "JUKEBOX", "CRAFTER")
                || ends(n, "_BUTTON", "_PRESSURE_PLATE") || n.equals("TARGET")) return REDSTONE;
        if (has(n, "GLASS", "CARPET", "BANNER", "CANDLE", "LANTERN", "TORCH", "PAINTING", "ITEM_FRAME", "FLOWER_POT",
                "CORAL", "TERRACOTTA", "CONCRETE", "SHULKER_BOX", "END_ROD", "GLOWSTONE", "SHROOMLIGHT", "ARMOR_STAND",
                "BOOKSHELF", "MUSIC_DISC", "POTTERY_SHERD", "SMITHING_TEMPLATE", "FROGLIGHT")
                || ends(n, "_BED", "_SIGN", "_HEAD", "_SKULL", "_WOOL", "_DYE", "_HANGING_SIGN")
                || n.equals("DRAGON_HEAD") || Tag.FLOWERS.isTagged(m) || Tag.SAPLINGS.isTagged(m)) return DEKOR;
        if (m.isBlock()) return BLOK;
        return MALZEME;
    }

    private void build() {
        List<Material> mats = new ArrayList<>();
        for (Material m : Material.values()) if (!skip(m)) mats.add(m);
        for (Material m : mats) {
            String cat = classify(m);
            double buy = buyPrice(m);
            double sell = sellOf(buy);
            Entry e = new Entry("m:" + m.name(), new ItemStack(m), buy, sell, cat, m.name().toLowerCase(Locale.ROOT));
            byCat.get(cat).add(e);
            all.add(e);
            matEntry.put(m, e);
        }
        List<Entry> books = new ArrayList<>();
        for (Enchantment en : Registry.ENCHANTMENT) {
            String key = en.getKey().getKey();
            double base = bookBase(key);
            for (int lvl = 1; lvl <= en.getMaxLevel(); lvl++) {
                ItemStack b = new ItemStack(Material.ENCHANTED_BOOK);
                EnchantmentStorageMeta meta = (EnchantmentStorageMeta) b.getItemMeta();
                meta.addStoredEnchant(en, lvl, true);
                meta.displayName(Util.c("&b" + Names.enchant(key) + " " + Names.roman(lvl)));
                b.setItemMeta(meta);
                double buy = tidy(base * Math.pow(2.2, lvl - 1));
                String id = "b:" + key + ":" + lvl;
                Entry e = new Entry(id, b, buy, sellOf(buy), BUYU,
                        (key + " " + Names.enchant(key)).toLowerCase(Locale.ROOT));
                books.add(e);
                bookById.put(id, e);
            }
        }
        books.sort(Comparator.comparing((Entry x) -> x.id));
        byCat.get(BUYU).addAll(books);
        all.addAll(books);
    }

    private double sellOf(double buy) {
        double s = buy * ratio;
        return s >= 10 ? Math.round(s) : Math.round(s * 100.0) / 100.0;
    }

    private static double bookBase(String key) {
        if (key.contains("curse")) return 100;
        return switch (key) {
            case "mending" -> 4000;
            case "unbreaking", "efficiency", "sharpness", "protection", "power", "looting", "fortune" -> 900;
            case "silk_touch", "infinity", "frost_walker", "soul_speed", "swift_sneak" -> 1800;
            case "wind_burst", "density", "breach" -> 2500;
            default -> 1000;
        };
    }

    // ---------- satis degeri ----------

    /** Tek bir esyanin (stack degil) satis degeri; satilamazsa 0. Stack icin miktar ile carpilir. */
    double sellValue(ItemStack it) {
        if (it == null || it.getType().isAir()) return 0;
        Material t = it.getType();
        if (t == Material.ENCHANTED_BOOK) {
            if (!(it.getItemMeta() instanceof EnchantmentStorageMeta sm) || sm.getStoredEnchants().size() != 1) return 0;
            Map.Entry<Enchantment, Integer> en = sm.getStoredEnchants().entrySet().iterator().next();
            Entry e = bookById.get("b:" + en.getKey().getKey().getKey() + ":" + en.getValue());
            return e == null ? 0 : e.sell * it.getAmount();
        }
        Entry e = matEntry.get(t);
        if (e == null) return 0;
        ItemStack probe = it.clone();
        probe.setAmount(1);
        double factor = 1;
        ItemMeta meta = probe.getItemMeta();
        if (meta instanceof Damageable d) {
            int max = t.getMaxDurability();
            if (max > 0 && d.hasDamage()) {
                factor = Math.max(0.05, 1.0 - (double) d.getDamage() / max);
                d.setDamage(0);
                probe.setItemMeta(d);
            }
        }
        if (!probe.isSimilar(new ItemStack(t))) return 0;
        return e.sell * factor * it.getAmount();
    }

    Entry entryOf(Material m) {
        return matEntry.get(m);
    }
}
