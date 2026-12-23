package net.yedili.oneblock;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class SellMenu {
    private final YediliOneBlock pl;

    SellMenu(YediliOneBlock pl) {
        this.pl = pl;
    }

    void open(Player p) {
        MenuHolder h = new MenuHolder("sell");
        Inventory inv = Bukkit.createInventory(h, 54, Util.c("&8Eşya Sat"));
        h.inv = inv;
        refresh(h);
        Util.snd(p, "block.chest.open", 0.7f, 1.2f);
        p.openInventory(inv);
    }

    double total(Inventory inv) {
        double t = 0;
        for (int i = 0; i < 53; i++) t += pl.catalog().sellValue(inv.getItem(i));
        return Money.round(t);
    }

    void refresh(MenuHolder h) {
        double t = total(h.inv);
        h.inv.setItem(53, Util.item(Material.LIME_STAINED_GLASS_PANE, "&aToplam: &f" + pl.cur() + Money.fmt(t),
                "&7Satılacak değer: &a" + pl.cur() + Money.full(t), "", "&7Menüyü kapatınca eşyalar otomatik satılır."));
    }

    void finish(Player p, MenuHolder h) {
        if (h.done) return;
        h.done = true;
        Inventory inv = h.inv;
        double total = 0;
        List<ItemStack> back = new ArrayList<>();
        for (int i = 0; i < 53; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            double v = pl.catalog().sellValue(it);
            if (v > 0) total += v;
            else back.add(it);
            inv.setItem(i, null);
        }
        total = Money.round(total);
        giveBack(p, back);
        if (total > 0) {
            pl.eco().add(p.getUniqueId(), total);
            p.sendActionBar(Util.c("&a+" + pl.cur() + Money.fmt(total) + " &7kazandın"));
            Util.snd(p, "entity.experience_orb.pickup", 1f, 1.3f);
            Util.snd(p, "block.note_block.bell", 0.8f, 1.6f);
        } else if (!back.isEmpty()) {
            p.sendActionBar(Util.c("&cBu eşyalar satılamaz, geri verildi."));
            Util.snd(p, "entity.villager.no", 1f, 1f);
        }
    }

    private void giveBack(Player p, List<ItemStack> items) {
        for (ItemStack it : items) {
            Map<Integer, ItemStack> rest = p.getInventory().addItem(it);
            for (ItemStack r : rest.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
        }
    }

    /** /sat el */
    void sellHand(Player p) {
        ItemStack it = p.getInventory().getItemInMainHand();
        double v = pl.catalog().sellValue(it);
        if (v <= 0) {
            Util.snd(p, "entity.villager.no", 1f, 1f);
            p.sendActionBar(Util.c("&cElindeki eşya satılamaz."));
            return;
        }
        p.getInventory().setItemInMainHand(null);
        paid(p, v);
    }

    /** /sat hepsi */
    void sellAll(Player p) {
        double total = 0;
        ItemStack[] c = p.getInventory().getStorageContents();
        for (int i = 0; i < c.length; i++) {
            double v = pl.catalog().sellValue(c[i]);
            if (v > 0) {
                total += v;
                c[i] = null;
            }
        }
        if (total <= 0) {
            Util.snd(p, "entity.villager.no", 1f, 1f);
            p.sendActionBar(Util.c("&cSatılacak eşya bulunamadı."));
            return;
        }
        p.getInventory().setStorageContents(c);
        paid(p, total);
    }

    private void paid(Player p, double v) {
        v = Money.round(v);
        pl.eco().add(p.getUniqueId(), v);
        p.sendActionBar(Util.c("&a+" + pl.cur() + Money.fmt(v) + " &7kazandın"));
        Util.snd(p, "entity.experience_orb.pickup", 1f, 1.3f);
        Util.snd(p, "block.note_block.bell", 0.8f, 1.6f);
    }
}
