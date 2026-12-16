package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.yedili.towny.ShopManager.Cat;
import net.yedili.towny.ShopManager.Entry;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /shop menuleri: ana menu -> kategori -> urun listesi (sayfali) -> miktar secimi (-1 -16 -32 -64 | +64 +32 +16 +1). */
final class ShopGUI implements Listener {
    enum Kind { MAIN, BLOCKS, LIST, BUY }

    static final class Holder implements InventoryHolder {
        final Kind kind;
        Cat cat;
        int page;
        String entryId;
        int qty = 1;
        final String[] ids = new String[54];
        Inventory inv;
        Holder(Kind kind) { this.kind = kind; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final YediliTowny pl;

    ShopGUI(YediliTowny pl) { this.pl = pl; }

    // ------------------------------------------------------------------ yardimcilar
    private Holder create(Kind k, int size, String title) {
        Holder h = new Holder(k);
        h.inv = Bukkit.createInventory(h, size, Messages.c(title));
        return h;
    }

    private ItemStack icon(Material m, String name, List<String> lore, int amount) {
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Messages.c(name).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Messages.c(s).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private void set(Holder h, int slot, Material m, String name, List<String> lore, String id, int amount) {
        h.inv.setItem(slot, icon(m, name, lore, amount));
        h.ids[slot] = id;
    }

    private void bg(Holder h) {
        ItemStack g = icon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), 1);
        for (int i = 0; i < h.inv.getSize(); i++) h.inv.setItem(i, g);
    }

    private String catName(Cat c) { return pl.msg.raw("magaza.kategori." + c.name().toLowerCase(Locale.ROOT) + ".ad"); }

    private List<String> catLore(Cat c, String... kv) {
        List<String> out = new ArrayList<>();
        for (String s : pl.msg.list("magaza.kategori." + c.name().toLowerCase(Locale.ROOT) + ".lore")) {
            for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
            out.add(s);
        }
        return out;
    }

    private void balance(Holder h, int slot, Player p) {
        set(h, slot, Material.SUNFLOWER, pl.msg.raw("magaza.btn.bakiye.ad"),
                List.of(pl.msg.raw("magaza.btn.bakiye.lore", "bakiye", pl.eco.fmt(pl.towns.res(p).balance))), "x", 1);
    }

    // ------------------------------------------------------------------ menuler
    void openMain(Player p) {
        Holder h = create(Kind.MAIN, 27, pl.msg.raw("magaza.baslik.ana"));
        bg(h);
        set(h, 10, Material.GOLDEN_APPLE, catName(Cat.YEMEK), catLore(Cat.YEMEK, "adet", String.valueOf(pl.shop.byCat.get(Cat.YEMEK).size())), "c:YEMEK", 1);
        set(h, 12, Material.NETHERITE_SWORD, catName(Cat.SAVAS), catLore(Cat.SAVAS, "adet", String.valueOf(pl.shop.byCat.get(Cat.SAVAS).size())), "c:SAVAS", 1);
        int blocks = 0;
        for (Cat c : new Cat[]{Cat.YAPI, Cat.DOGA, Cat.CAM, Cat.SUS, Cat.REDSTONE}) blocks += pl.shop.byCat.get(c).size();
        set(h, 14, Material.BRICKS, pl.msg.raw("magaza.kategori.blok.ad"), List.of(pl.msg.raw("magaza.kategori.blok.lore", "adet", String.valueOf(blocks))), "blocks", 1);
        set(h, 16, Material.ENDER_CHEST, catName(Cat.DEPOLAMA), catLore(Cat.DEPOLAMA, "adet", String.valueOf(pl.shop.byCat.get(Cat.DEPOLAMA).size())), "c:DEPOLAMA", 1);
        balance(h, 4, p);
        set(h, 22, Material.RED_DYE, pl.msg.raw("magaza.btn.kapat.ad"), List.of(), "close", 1);
        p.openInventory(h.inv);
    }

    void openBlocks(Player p) {
        Holder h = create(Kind.BLOCKS, 27, pl.msg.raw("magaza.baslik.blok"));
        bg(h);
        Cat[] cs = {Cat.YAPI, Cat.DOGA, Cat.CAM, Cat.SUS, Cat.REDSTONE};
        Material[] ic = {Material.STONE_BRICKS, Material.GRASS_BLOCK, Material.GLASS, Material.PAINTING, Material.REDSTONE};
        int[] slots = {10, 11, 12, 13, 14};
        for (int i = 0; i < cs.length; i++) {
            set(h, slots[i], ic[i], catName(cs[i]), catLore(cs[i], "adet", String.valueOf(pl.shop.byCat.get(cs[i]).size())), "c:" + cs[i].name(), 1);
        }
        balance(h, 16, p);
        set(h, 18, Material.ARROW, pl.msg.raw("magaza.btn.geri.ad"), List.of(), "main", 1);
        p.openInventory(h.inv);
    }

    void openList(Player p, Cat cat, int page) {
        List<Entry> all = pl.shop.byCat.get(cat);
        int pages = Math.max(1, (all.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = create(Kind.LIST, 54, pl.msg.raw("magaza.baslik.liste", "kategori", catName(cat), "sayfa", String.valueOf(page + 1), "toplam", String.valueOf(pages)));
        h.cat = cat;
        h.page = page;
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= all.size()) break;
            Entry e = all.get(idx);
            ItemStack it = e.item().clone();
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            for (String s : pl.msg.list("magaza.urun.lore")) {
                lore.add(Messages.c(s.replace("{fiyat}", pl.eco.fmt(e.price()))).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);
            it.setItemMeta(meta);
            h.inv.setItem(i, it);
            h.ids[i] = "i:" + e.id();
        }
        ItemStack g = icon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of(), 1);
        for (int i = 45; i < 54; i++) h.inv.setItem(i, g);
        set(h, 45, Material.ARROW, pl.msg.raw("magaza.btn.geri.ad"), List.of(), "back", 1);
        if (page > 0) set(h, 48, Material.SPECTRAL_ARROW, pl.msg.raw("magaza.btn.onceki.ad"), List.of(), "prev", 1);
        set(h, 49, Material.PAPER, pl.msg.raw("magaza.btn.sayfa.ad", "sayfa", String.valueOf(page + 1), "toplam", String.valueOf(pages)), List.of(), "x", page + 1);
        if (page < pages - 1) set(h, 50, Material.SPECTRAL_ARROW, pl.msg.raw("magaza.btn.sonraki.ad"), List.of(), "next", 1);
        balance(h, 53, p);
        p.openInventory(h.inv);
    }

    void openBuy(Player p, Entry e, int qty, Cat backCat, int backPage) {
        Holder h = create(Kind.BUY, 54, pl.msg.raw("magaza.baslik.al"));
        h.entryId = e.id();
        h.cat = backCat;
        h.page = backPage;
        h.qty = Math.max(1, Math.min(pl.shop.maxQty, qty));
        render(h, p, e);
        p.openInventory(h.inv);
    }

    private void render(Holder h, Player p, Entry e) {
        bg(h);
        long total = e.price() * h.qty;
        long bal = pl.towns.res(p).balance;
        // secilen urun
        ItemStack it = e.item().clone();
        it.setAmount(Math.max(1, Math.min(it.getMaxStackSize(), h.qty)));
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        lore.add(Messages.c(pl.msg.raw("magaza.al.adet", "adet", String.valueOf(h.qty))).decoration(TextDecoration.ITALIC, false));
        lore.add(Messages.c(pl.msg.raw("magaza.al.birim", "fiyat", pl.eco.fmt(e.price()))).decoration(TextDecoration.ITALIC, false));
        lore.add(Messages.c(pl.msg.raw("magaza.al.toplam", "toplam", pl.eco.fmt(total))).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);
        it.setItemMeta(meta);
        h.inv.setItem(13, it);
        h.ids[13] = "x";
        // miktar dugmeleri: -1 -16 -32 -64 | bilgi | +64 +32 +16 +1
        int[] minus = {1, 16, 32, 64};
        int[] plus = {64, 32, 16, 1};
        for (int i = 0; i < 4; i++) {
            set(h, 18 + i, Material.RED_STAINED_GLASS_PANE, pl.msg.raw("magaza.btn.eksi.ad", "n", String.valueOf(minus[i])),
                    List.of(pl.msg.raw("magaza.btn.eksi.lore")), "q:-" + minus[i], minus[i]);
            set(h, 23 + i, Material.LIME_STAINED_GLASS_PANE, pl.msg.raw("magaza.btn.arti.ad", "n", String.valueOf(plus[i])),
                    List.of(pl.msg.raw("magaza.btn.arti.lore")), "q:+" + plus[i], plus[i]);
        }
        set(h, 22, Material.SUNFLOWER, pl.msg.raw("magaza.btn.bilgi.ad", "adet", String.valueOf(h.qty)),
                List.of(pl.msg.raw("magaza.al.toplam", "toplam", pl.eco.fmt(total)),
                        pl.msg.raw("magaza.btn.bakiye.lore", "bakiye", pl.eco.fmt(bal))), "x", Math.min(64, h.qty));
        set(h, 31, Material.BARRIER, pl.msg.raw("magaza.btn.sifirla.ad"), List.of(pl.msg.raw("magaza.btn.sifirla.lore")), "q:reset", 1);
        set(h, 40, bal >= total ? Material.EMERALD_BLOCK : Material.REDSTONE_BLOCK, pl.msg.raw("magaza.btn.satinal.ad"),
                List.of(pl.msg.raw("magaza.al.toplam", "toplam", pl.eco.fmt(total)), pl.msg.raw(bal >= total ? "magaza.btn.satinal.lore" : "magaza.btn.satinal.yetersiz")), "buy", 1);
        set(h, 45, Material.ARROW, pl.msg.raw("magaza.btn.geri.ad"), List.of(), "back", 1);
        balance(h, 53, p);
    }

    // ------------------------------------------------------------------ tiklama
    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onOpenSound(org.bukkit.event.inventory.InventoryOpenEvent oe) {
        if (!(oe.getInventory().getHolder() instanceof Holder) || !(oe.getPlayer() instanceof Player pp)) return;
        pp.playSound(pp.getLocation(), org.bukkit.Sound.BLOCK_ENDER_CHEST_OPEN, 0.4f, 1.5f);
        pp.playSound(pp.getLocation(), org.bukkit.Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent ev) {
        if (!(ev.getInventory().getHolder() instanceof Holder h)) return;
        ev.setCancelled(true);
        if (!(ev.getWhoClicked() instanceof Player p)) return;
        if (ev.getClickedInventory() == null || ev.getClickedInventory() != ev.getInventory()) return;
        int s = ev.getRawSlot();
        if (s < 0 || s >= 54 || h.ids[s] == null) return;
        String id = h.ids[s];
        if (id.equals("x")) return;
        p.playSound(p.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.6f, id.equals("back") || id.equals("main") || id.equals("close") ? 0.8f : 1.2f);
        Bukkit.getScheduler().runTask(pl, () -> handle(p, h, id));
    }

    private void handle(Player p, Holder h, String id) {
        switch (h.kind) {
            case MAIN -> {
                if (id.equals("close")) p.closeInventory();
                else if (id.equals("blocks")) openBlocks(p);
                else if (id.startsWith("c:")) openList(p, Cat.valueOf(id.substring(2)), 0);
            }
            case BLOCKS -> {
                if (id.equals("main")) openMain(p);
                else if (id.startsWith("c:")) openList(p, Cat.valueOf(id.substring(2)), 0);
            }
            case LIST -> {
                switch (id) {
                    case "back" -> { if (h.cat == Cat.YEMEK || h.cat == Cat.SAVAS || h.cat == Cat.DEPOLAMA) openMain(p); else openBlocks(p); }
                    case "prev" -> openList(p, h.cat, h.page - 1);
                    case "next" -> openList(p, h.cat, h.page + 1);
                    default -> {
                        if (id.startsWith("i:")) {
                            Entry e = pl.shop.byId.get(id.substring(2));
                            if (e != null) openBuy(p, e, 1, h.cat, h.page);
                        }
                    }
                }
            }
            case BUY -> {
                Entry e = pl.shop.byId.get(h.entryId);
                if (e == null) { p.closeInventory(); return; }
                if (id.equals("back")) { openList(p, h.cat, h.page); return; }
                if (id.equals("buy")) {
                    pl.shop.buy(p, e, h.qty);
                    render(h, p, e);
                    return;
                }
                if (id.equals("q:reset")) h.qty = 1;
                else if (id.startsWith("q:")) {
                    int d = Integer.parseInt(id.substring(2).replace("+", ""));
                    h.qty = Math.max(1, Math.min(pl.shop.maxQty, h.qty + d));
                }
                render(h, p, e);
            }
        }
    }
}
