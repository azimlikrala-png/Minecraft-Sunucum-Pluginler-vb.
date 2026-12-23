package net.yedili.oneblock;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

final class Util {
    private Util() {}

    static final LegacyComponentSerializer LEG = LegacyComponentSerializer.legacyAmpersand();

    static Component c(String s) {
        return LEG.deserialize(s == null ? "" : s).decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.displayName(c(name));
        if (lore != null && !lore.isEmpty()) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(c(s));
            meta.lore(l);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        it.setItemMeta(meta);
        return it;
    }

    static ItemStack item(Material m, String name, String... lore) {
        return item(m, name, List.of(lore));
    }

    static void snd(Player p, String key, float vol, float pitch) {
        p.playSound(p.getLocation(), key, vol, pitch);
    }
}
