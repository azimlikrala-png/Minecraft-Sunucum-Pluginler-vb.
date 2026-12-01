package net.yedili.box;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 36 ozel esya: 3 tema x 12 tur. Her biri vanilla bir esyanin uzerine item_model ile oturur. */
final class Items {
    static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();
    static final NamespacedKey ID_KEY = new NamespacedKey("yedilibox", "id");

    record Def(String id, String theme, String kind, String base, String name) {
        NamespacedKey model() { return new NamespacedKey("yedili", id); }
        Material material() {
            Material m = Material.matchMaterial(base);
            return m != null ? m : Material.NETHERITE_SWORD;
        }
    }

    static final Map<String, String[]> THEMES = new LinkedHashMap<>(); // theme -> {Ad, renk}
    static final Map<String, String[]> KINDS = new LinkedHashMap<>();  // kind -> {baseMaterial, TrAd}
    static final List<Def> ALL = new ArrayList<>();
    static final Map<String, Def> BY_ID = new LinkedHashMap<>();

    static {
        THEMES.put("venom", new String[]{"Venom", "&5"});
        THEMES.put("buzul", new String[]{"Buzul", "&b"});
        THEMES.put("alev", new String[]{"Alev", "&6"});
        KINDS.put("sword", new String[]{"NETHERITE_SWORD", "Kılıcı"});
        KINDS.put("pickaxe", new String[]{"NETHERITE_PICKAXE", "Kazması"});
        KINDS.put("axe", new String[]{"NETHERITE_AXE", "Baltası"});
        KINDS.put("shovel", new String[]{"NETHERITE_SHOVEL", "Küreği"});
        KINDS.put("trident", new String[]{"TRIDENT", "Üçlü Mızrağı"});
        KINDS.put("spear", new String[]{"NETHERITE_SPEAR", "Mızrağı"});
        KINDS.put("mace", new String[]{"MACE", "Gürzü"});
        KINDS.put("elytra", new String[]{"ELYTRA", "Kanatları"});
        KINDS.put("helmet", new String[]{"NETHERITE_HELMET", "Miğferi"});
        KINDS.put("chestplate", new String[]{"NETHERITE_CHESTPLATE", "Göğüslüğü"});
        KINDS.put("leggings", new String[]{"NETHERITE_LEGGINGS", "Pantolonu"});
        KINDS.put("boots", new String[]{"NETHERITE_BOOTS", "Botları"});
        for (String t : THEMES.keySet())
            for (Map.Entry<String, String[]> k : KINDS.entrySet()) {
                Def d = new Def(t + "_" + k.getKey(), t, k.getKey(), k.getValue()[0], k.getValue()[1]);
                ALL.add(d);
                BY_ID.put(d.id(), d);
            }
    }

    static ItemStack make(Def d) {
        ItemStack it = new ItemStack(d.material());
        ItemMeta m = it.getItemMeta();
        String[] th = THEMES.get(d.theme());
        m.displayName(deco(th[1] + "&l" + th[0] + " " + d.name()));
        applyLook(m, d);
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, d.id());
        it.setItemMeta(m);
        return it;
    }

    /** item_model + (zirhsa) giyilince gorunen ozel model. Eski esyalari yenilemek icin tekrar cagrilabilir. */
    static void applyLook(ItemMeta m, Def d) {
        m.setItemModel(d.model());
        EquipmentSlot slot = switch (d.kind()) {
            case "helmet" -> EquipmentSlot.HEAD;
            case "chestplate", "elytra" -> EquipmentSlot.CHEST;
            case "leggings" -> EquipmentSlot.LEGS;
            case "boots" -> EquipmentSlot.FEET;
            default -> null;
        };
        if (slot != null) {
            EquippableComponent eq = m.getEquippable();
            eq.setSlot(slot);
            eq.setModel(new NamespacedKey("yedili", d.kind().equals("elytra") ? d.theme() + "_wings" : d.theme()));
            m.setEquippable(eq);
        }
    }

    /** {Guc adi, aciklama satirlari...} */
    static String[] desc(String theme, String kind) {
        String t = theme;
        switch (kind) {
            case "sword": return switch (t) {
                case "venom" -> new String[]{"Zehir Çarpması", "Vurunca zehirler, bazen yakındakileri havaya fırlatır.", "Sağ tık: zehir topu (hasar + zehir + wither)."};
                case "buzul" -> new String[]{"Buz Çarpması", "Vurunca yavaşlatır, belli aralıkla 5 sn dondurur.", "Sağ tık: buz topu (hasar + yavaşlama)."};
                default -> new String[]{"Ejderha Alevi", "Vurunca yakar, level 3'ten sonra çevreye alev yayar.", "Sağ tık: ejderha topu (hasar + 3 sn yavaşlatma)."};
            };
            case "pickaxe": return switch (t) {
                case "venom" -> new String[]{"Zehir Gözü", "Elde tutarken gece görüşü ve kazma hızı verir."};
                case "buzul" -> new String[]{"Kristal Hız", "Elde tutarken çok yüksek kazma hızı verir."};
                default -> new String[]{"Eritici", "Kazılan madenleri otomatik eritir, kazma hızı verir."};
            };
            case "axe": return switch (t) {
                case "venom" -> new String[]{"Kanama", "Vurunca kanatır (wither), level başına bonus hasar verir."};
                case "buzul" -> new String[]{"Buz Kırığı", "Yavaşlamış veya donmuş hedeflere ekstra hasar verir."};
                default -> new String[]{"Lav Yarığı", "Vurduğun kişinin yanındakilere de alev hasarı verir."};
            };
            case "shovel": return switch (t) {
                case "venom" -> new String[]{"Çevik Adım", "Elde tutarken zıplama ve hız verir."};
                case "buzul" -> new String[]{"Buz Pateni", "Elde tutarken yüksek hız verir."};
                default -> new String[]{"Kor Adımı", "Elde tutarken ateş direnci ve hız verir."};
            };
            case "trident": return switch (t) {
                case "venom" -> new String[]{"Zehir Çekimi", "Vurduğun hedefi sana doğru çeker ve zehirler."};
                case "buzul" -> new String[]{"Buz Halkası", "Vurunca çevredekileri yavaşlatır."};
                default -> new String[]{"Yıldırım", "Vurunca hedefe yıldırım düşürür."};
            };
            case "spear": return switch (t) {
                case "venom" -> new String[]{"Zehirli Atılış", "Sağ tık: ileri atıl, çarptıklarını zehirle."};
                case "buzul" -> new String[]{"Buz Atılışı", "Sağ tık: ileri atıl, çarptıklarını yavaşlat."};
                default -> new String[]{"Alev Atılışı", "Sağ tık: ileri atıl, çarptıklarını yak."};
            };
            case "mace": return switch (t) {
                case "venom" -> new String[]{"Venom Dalışı", "Havadan düşerek vurunca zehir şoku: hasar, zehir ve venom sesi."};
                case "buzul" -> new String[]{"Buz Çöküşü", "Havadan düşerek vurunca buz şoku: hasar ve dondurma."};
                default -> new String[]{"Magma Çöküşü", "Havadan düşerek vurunca alev şoku: hasar ve yakma."};
            };
            default: {
                String bonus = switch (t) {
                    case "venom" -> "zehir ve wither bağışıklığı, saldıranı zehirler";
                    case "buzul" -> "donma bağışıklığı, saldıranı yavaşlatır";
                    default -> "ateş ve lav bağışıklığı, vuranı yakar";
                };
                String extra = kind.equals("elytra") ? "Duvara çarpma hasarını engeller." : "Her parça hasarı azaltır.";
                return new String[]{"Set Gücü", extra, "4 parça takınca: " + bonus + "."};
            }
        }
    }

    static Component deco(String legacy) {
        return LEG.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }
}
