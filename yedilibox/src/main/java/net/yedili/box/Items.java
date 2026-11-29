package net.yedili.box;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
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
        m.lore(List.of(deco(th[1] + th[0] + " serisi &7- YediliNETWORK"), deco("&7Seviye: &e1 &8(0/" + 40 + ")")));
        m.setItemModel(d.model());
        m.setUnbreakable(true);
        m.getPersistentDataContainer().set(ID_KEY, PersistentDataType.STRING, d.id());
        it.setItemMeta(m);
        return it;
    }

    static Component deco(String legacy) {
        return LEG.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }
}
