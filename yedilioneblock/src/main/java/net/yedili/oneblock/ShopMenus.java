package net.yedili.oneblock;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ShopMenus {
    private final YediliOneBlock pl;

    ShopMenus(YediliOneBlock pl) {
        this.pl = pl;
    }

    private String m(double v) {
        return "&a" + pl.cur() + Money.fmt(v);
    }

    private static ItemStack pane(Material mat) {
        return Util.item(mat, " ");
    }

    private static Material catIcon(String c) {
        return switch (c) {
            case Catalog.BLOK -> Material.GRASS_BLOCK;
            case Catalog.DEKOR -> Material.FLOWER_POT;
            case Catalog.SAVAS -> Material.DIAMOND_SWORD;
            case Catalog.YEMEK -> Material.COOKED_BEEF;
            case Catalog.BUYU -> Material.ENCHANTED_BOOK;
            case Catalog.ALET -> Material.DIAMOND_PICKAXE;
            case Catalog.REDSTONE -> Material.REDSTONE;
            default -> Material.IRON_INGOT;
        };
    }

    void openMain(Player p) {
        MenuHolder h = new MenuHolder("main");
        Inventory inv = Bukkit.createInventory(h, 27, Util.c("&8Market"));
        h.inv = inv;
        for (int i = 0; i < 27; i++) inv.setItem(i, pane(Material.GRAY_STAINED_GLASS_PANE));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 22};
        for (int i = 0; i < Catalog.CATS.size(); i++) {
            String c = Catalog.CATS.get(i);
            inv.setItem(slots[i], Util.item(catIcon(c), "&e&l" + c,
                    "&7" + pl.catalog().byCat.get(c).size() + " ürün", "", "&eTıkla: &7aç"));
            h.data.put(slots[i], c);
        }
        inv.setItem(4, Util.item(Material.GOLD_INGOT, "&6Bakiyen", "&a" + pl.cur() + Money.full(pl.eco().get(p.getUniqueId()))));
        inv.setItem(26, Util.item(Material.HOPPER, "&eSat", "&7Eşyalarını satmak için tıkla"));
        h.click = e -> {
            int s = e.getRawSlot();
            if (s == 26) {
                Util.snd(p, "ui.button.click", 0.6f, 1.2f);
                pl.sell().open(p);
                return;
            }
            Object o = h.data.get(s);
            if (o instanceof String c) {
                Util.snd(p, "ui.button.click", 0.6f, 1.2f);
                openList(p, "&8Market &7» &8" + c, pl.catalog().byCat.get(c), 0);
            }
        };
        p.openInventory(inv);
    }

    void openList(Player p, String title, List<Catalog.Entry> list, int page) {
        MenuHolder h = new MenuHolder("list");
        Inventory inv = Bukkit.createInventory(h, 54, Util.c(title));
        h.inv = inv;
        h.page = page;
        h.ref = list;
        int pages = Math.max(1, (list.size() + 44) / 45);
        if (page >= pages) page = pages - 1;
        h.page = page;
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= list.size()) break;
            Catalog.Entry e = list.get(idx);
            ItemStack it = e.stack.clone();
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new ArrayList<>();
            lore.add(Util.c(""));
            lore.add(Util.c("&7Alış: " + m(e.buy)));
            lore.add(Util.c("&7Satış: &e" + pl.cur() + Money.fmt(e.sell)));
            lore.add(Util.c(""));
            lore.add(Util.c("&eTıkla: &7satın al"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            h.data.put(i, e);
        }
        for (int i = 45; i < 54; i++) inv.setItem(i, pane(Material.BLACK_STAINED_GLASS_PANE));
        inv.setItem(49, Util.item(Material.BARRIER, "&cKategoriler",
                "&7Bakiye: " + m(pl.eco().get(p.getUniqueId())), "&7Sayfa " + (page + 1) + "/" + pages));
        if (page > 0) inv.setItem(45, Util.item(Material.ARROW, "&e« Önceki sayfa"));
        if (page + 1 < pages) inv.setItem(53, Util.item(Material.ARROW, "&eSonraki sayfa »"));
        final int pg = page;
        h.click = ev -> {
            int s = ev.getRawSlot();
            if (s == 49) {
                Util.snd(p, "ui.button.click", 0.6f, 0.9f);
                openMain(p);
            } else if (s == 45 && pg > 0) {
                Util.snd(p, "item.book.page_turn", 0.8f, 1f);
                openList(p, title, list, pg - 1);
            } else if (s == 53 && pg + 1 < pages) {
                Util.snd(p, "item.book.page_turn", 0.8f, 1f);
                openList(p, title, list, pg + 1);
            } else if (s >= 0 && s < 45 && h.data.get(s) instanceof Catalog.Entry e) {
                Util.snd(p, "ui.button.click", 0.6f, 1.3f);
                openQty(p, e, 1, () -> openList(p, title, list, pg));
            }
        };
        p.openInventory(inv);
    }

    private int maxAmount(Catalog.Entry e) {
        return Math.min(2304, e.stack.getMaxStackSize() * 36);
    }

    void openQty(Player p, Catalog.Entry e, int amount, Runnable back) {
        MenuHolder h = new MenuHolder("qty");
        Inventory inv = Bukkit.createInventory(h, 36, Util.c("&8Satın al"));
        h.inv = inv;
        h.amount = Math.max(1, Math.min(amount, maxAmount(e)));
        h.ref = e;
        for (int i = 0; i < 36; i++) inv.setItem(i, pane(Material.GRAY_STAINED_GLASS_PANE));
        render(p, h, e);
        h.click = ev -> {
            int s = ev.getRawSlot();
            int d = switch (s) {
                case 10 -> -32;
                case 11 -> -8;
                case 12 -> -1;
                case 14 -> 1;
                case 15 -> 8;
                case 16 -> 32;
                default -> 0;
            };
            if (d != 0) {
                int na = Math.max(1, Math.min(maxAmount(e), h.amount + d));
                Util.snd(p, "block.note_block.hat", 0.8f, d > 0 ? 1.4f : 0.8f);
                h.amount = na;
                render(p, h, e);
            } else if (s == 22) {
                buy(p, e, h.amount);
                render(p, h, e);
            } else if (s == 31) {
                Util.snd(p, "ui.button.click", 0.6f, 0.9f);
                back.run();
            }
        };
        p.openInventory(inv);
    }

    private void render(Player p, MenuHolder h, Catalog.Entry e) {
        Inventory inv = h.inv;
        double total = Money.round(e.buy * h.amount);
        ItemStack show = e.stack.clone();
        show.setAmount(Math.min(h.amount, show.getMaxStackSize()));
        ItemMeta meta = show.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(Util.c(""));
        lore.add(Util.c("&7Miktar: &f" + h.amount));
        lore.add(Util.c("&7Birim fiyat: " + m(e.buy)));
        lore.add(Util.c("&7Toplam: " + m(total)));
        meta.lore(lore);
        show.setItemMeta(meta);
        inv.setItem(13, show);
        inv.setItem(10, Util.item(Material.RED_STAINED_GLASS_PANE, "&c-32"));
        inv.setItem(11, Util.item(Material.RED_STAINED_GLASS_PANE, "&c-8"));
        inv.setItem(12, Util.item(Material.RED_STAINED_GLASS_PANE, "&c-1"));
        inv.setItem(14, Util.item(Material.LIME_STAINED_GLASS_PANE, "&a+1"));
        inv.setItem(15, Util.item(Material.LIME_STAINED_GLASS_PANE, "&a+8"));
        inv.setItem(16, Util.item(Material.LIME_STAINED_GLASS_PANE, "&a+32"));
        inv.setItem(22, Util.item(Material.LIME_CONCRETE, "&a&lSatın al",
                "&7Miktar: &f" + h.amount, "&7Tutar: " + m(total),
                "&7Bakiyen: " + m(pl.eco().get(p.getUniqueId())), "", "&eTıkla: &7onayla"));
        inv.setItem(31, Util.item(Material.ARROW, "&eGeri"));
    }

    private int freeSpace(Player p, ItemStack proto) {
        int free = 0;
        int max = proto.getMaxStackSize();
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s == null || s.getType().isAir()) free += max;
            else if (s.isSimilar(proto)) free += Math.max(0, max - s.getAmount());
        }
        return free;
    }

    private void buy(Player p, Catalog.Entry e, int amount) {
        double total = Money.round(e.buy * amount);
        if (freeSpace(p, e.stack) < amount) {
            Util.snd(p, "entity.villager.no", 1f, 1f);
            p.sendActionBar(Util.c("&cEnvanterinde yeterli yer yok!"));
            return;
        }
        if (!pl.eco().take(p.getUniqueId(), total)) {
            Util.snd(p, "entity.villager.no", 1f, 1f);
            p.sendActionBar(Util.c("&cYetersiz bakiye! &7Gereken: " + m(total)));
            return;
        }
        int left = amount;
        int max = e.stack.getMaxStackSize();
        while (left > 0) {
            int n = Math.min(left, max);
            ItemStack s = e.stack.clone();
            s.setAmount(n);
            Map<Integer, ItemStack> rest = p.getInventory().addItem(s);
            for (ItemStack r : rest.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
            left -= n;
        }
        Util.snd(p, "entity.experience_orb.pickup", 1f, 1.2f);
        Util.snd(p, "block.note_block.chime", 0.8f, 1.5f);
        p.sendActionBar(Util.c("&a" + amount + " adet satın alındı &7(-" + pl.cur() + Money.fmt(total) + ")"));
    }
}
