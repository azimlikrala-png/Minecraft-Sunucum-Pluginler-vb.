package net.yedili.box;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Set;

/** Bir YediliBox esyasinin tema (venom/buzul/alev) ve turu (sword...). */
record YItem(String theme, String kind) {
    static final Set<String> WEAPONS = Set.of("sword", "axe", "mace", "spear", "trident");
    static final Set<String> ARMOR = Set.of("helmet", "chestplate", "leggings", "boots", "elytra");

    boolean weapon() { return WEAPONS.contains(kind); }
    boolean armor() { return ARMOR.contains(kind); }

    static YItem of(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        ItemMeta m = it.getItemMeta();
        String id = m.getPersistentDataContainer().get(Items.ID_KEY, PersistentDataType.STRING);
        if (id == null) return null;
        Items.Def d = Items.BY_ID.get(id);
        return d == null ? null : new YItem(d.theme(), d.kind());
    }
}
