package net.yedili.towny;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Turkce sandik menuleri: kasaba paneli, banka, meslek, tuccar pazari. Bedrock (dokunmatik) uyumlu. */
final class TownGUI implements Listener {
    enum Type { MAIN, NOTOWN, JOBS, SHOP, BANK, PERMS, MEMBERS, MEMBERPERMS }

    static final class Holder implements InventoryHolder {
        final Type type;
        final String[] ids = new String[54];
        UUID target;
        private Inventory inv;
        Holder(Type type) { this.type = type; }
        @Override public @NotNull Inventory getInventory() { return inv; }
    }

    private final YediliTowny pl;
    private final Map<UUID, String> prompts = new HashMap<>();

    TownGUI(YediliTowny pl) { this.pl = pl; }

    // ------------------------------------------------------------------ yardimcilar
    private Holder create(Type type, int size, String titleKey) {
        Holder h = new Holder(type);
        h.inv = Bukkit.createInventory(h, size, Messages.c(pl.msg.raw(titleKey)));
        return h;
    }

    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Messages.c(name).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Messages.c(s).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private List<String> fill(List<String> in, String... kv) {
        List<String> out = new ArrayList<>();
        for (String s : in) {
            for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("{" + kv[i] + "}", kv[i + 1]);
            out.add(s);
        }
        return out;
    }

    /** gui.btn.<id>.ad ve gui.btn.<id>.lore anahtarlarindan dugme koyar. */
    private void btn(Holder h, int slot, Material m, String id, String... kv) {
        String name = pl.msg.raw("gui.btn." + id + ".ad", kv);
        h.inv.setItem(slot, item(m, name, fill(pl.msg.list("gui.btn." + id + ".lore"), kv)));
        h.ids[slot] = id;
    }

    private void background(Holder h) {
        ItemStack g = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < h.inv.getSize(); i++) h.inv.setItem(i, g);
    }

    // ------------------------------------------------------------------ menuler
    void open(Player p) {
        Town t = pl.towns.townOf(p);
        if (t == null) openNoTown(p); else openMain(p, t);
    }

    private void openMain(Player p, Town t) {
        Resident r = pl.towns.res(p);
        Holder h = create(Type.MAIN, 36, "gui.baslik.ana");
        background(h);
        String bal = pl.eco.fmt(r.balance);
        btn(h, 10, Material.GRASS_BLOCK, "claim", "maliyet", pl.eco.fmt(pl.towns.claimCost(t)), "seviye", pl.towns.levelName(t));
        btn(h, 11, Material.BARRIER, "unclaim");
        btn(h, 12, Material.GOLD_BLOCK, "bank", "banka", pl.eco.fmt(t.bank));
        btn(h, 13, Material.GOLD_INGOT, "gold", "kur", String.format(java.util.Locale.US, "%.2f", pl.eco.goldRate()));
        btn(h, 14, Material.IRON_PICKAXE, "job", "meslek", pl.jobs.jobName(r.job));
        btn(h, 15, Material.PAPER, "invite");
        btn(h, 16, Material.BELL, "alarm", "durum", pl.msg.raw(t.alarm ? "gui.acik" : "gui.kapali"));
        btn(h, 19, Material.ENDER_EYE, "border", "durum", pl.msg.raw(r.border ? "gui.acik" : "gui.kapali"));
        btn(h, 20, Material.BOOK, "info");
        btn(h, 21, Material.EMERALD, "shop");
        btn(h, 22, Material.FILLED_MAP, "map");
        btn(h, 23, Material.SUNFLOWER, "balance", "bakiye", bal);
        btn(h, 24, Material.WHITE_BANNER, "nation");
        btn(h, 25, Material.CHEST, "magaza");
        btn(h, 26, Material.ENDER_PEARL, "rtp");
        btn(h, 28, Material.COMMAND_BLOCK, "izinler");
        btn(h, 29, Material.RED_BED, "spawn");
        btn(h, 31, Material.RED_DYE, "close");
        p.openInventory(h.inv);
    }

    private void openNoTown(Player p) {
        Resident r = pl.towns.res(p);
        Holder h = create(Type.NOTOWN, 27, "gui.baslik.ana");
        background(h);
        btn(h, 10, Material.OAK_SAPLING, "create", "maliyet", pl.eco.fmt(pl.getConfig().getLong("kasaba.kurma-maliyeti", 500)));
        btn(h, 11, Material.GOLD_INGOT, "gold", "kur", String.format(java.util.Locale.US, "%.2f", pl.eco.goldRate()));
        btn(h, 12, Material.IRON_PICKAXE, "job", "meslek", pl.jobs.jobName(r.job));
        btn(h, 13, Material.EMERALD, "shop");
        btn(h, 14, Material.FILLED_MAP, "map");
        btn(h, 15, Material.SUNFLOWER, "balance", "bakiye", pl.eco.fmt(r.balance));
        btn(h, 16, Material.RED_DYE, "close");
        btn(h, 17, Material.CHEST, "magaza");
        btn(h, 18, Material.ENDER_PEARL, "rtp");
        p.openInventory(h.inv);
    }

    void openJobs(Player p) {
        Resident r = pl.towns.res(p);
        Holder h = create(Type.JOBS, 27, "gui.baslik.meslek");
        background(h);
        Material[] icons = {Material.IRON_PICKAXE, Material.IRON_HOE, Material.IRON_AXE, Material.IRON_SWORD};
        int[] slots = {10, 12, 14, 16};
        for (int i = 0; i < 4; i++) {
            String job = JobAndShopManager.JOBS.get(i);
            btn(h, slots[i], icons[i], "job_" + job.toLowerCase(java.util.Locale.ROOT),
                    "durum", pl.msg.raw(job.equals(r.job) ? "gui.secili" : "gui.sec"));
            h.ids[slots[i]] = "job:" + job;
        }
        btn(h, 22, Material.BARRIER, "job_leave");
        btn(h, 18, Material.ARROW, "back");
        p.openInventory(h.inv);
    }

    private static final long[] BANK_AMTS = {10, 50, 100, 500, 1000, 5000, 10000};

    void openBank(Player p) {
        Town t = pl.towns.townOf(p);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return; }
        Holder h = create(Type.BANK, 36, "gui.baslik.banka");
        background(h);
        for (int i = 0; i < BANK_AMTS.length; i++) {
            btn(h, 10 + i, Material.LIME_DYE, "deposit", "miktar", pl.eco.fmt(BANK_AMTS[i]));
            h.ids[10 + i] = "d:" + BANK_AMTS[i];
            btn(h, 19 + i, Material.RED_DYE, "withdraw", "miktar", pl.eco.fmt(BANK_AMTS[i]));
            h.ids[19 + i] = "w:" + BANK_AMTS[i];
        }
        long bal = pl.eco.bal(p.getUniqueId());
        h.inv.setItem(29, item(Material.OAK_SIGN, "&a&lİstediğin kadar YATIR", List.of("&7Tıkla, sohbete miktarı yaz.", "&8Örnek: 68, 1.5k, 2m")));
        h.ids[29] = "dcustom";
        h.inv.setItem(30, item(Material.HOPPER, "&a&lHepsini yatır", List.of("&7Cüzdanındaki tüm parayı yatırır.", "&7Cüzdan: &e" + pl.eco.fmt(bal))));
        h.ids[30] = "dall";
        btn(h, 31, Material.GOLD_BLOCK, "bankinfo", "banka", pl.eco.fmt(t.bank), "borc", pl.eco.fmt(t.debt), "vergi", pl.eco.fmt(t.tax));
        h.inv.setItem(32, item(Material.DISPENSER, "&c&lHepsini çek", List.of("&7Bankadaki tüm parayı çeker.", "&7Banka: &e" + pl.eco.fmt(t.bank))));
        h.ids[32] = "wall";
        h.inv.setItem(33, item(Material.SPRUCE_SIGN, "&c&lİstediğin kadar ÇEK", List.of("&7Tıkla, sohbete miktarı yaz.", "&8Örnek: 68, 1.5k, 2m")));
        h.ids[33] = "wcustom";
        btn(h, 27, Material.ARROW, "back");
        p.openInventory(h.inv);
    }

    void openShop(Player p) {
        Holder h = create(Type.SHOP, 54, "gui.baslik.pazar");
        int slot = 0;
        for (Map.Entry<Material, Long> en : pl.jobs.prices.entrySet()) {
            if (slot >= 45) break;
            Material m = en.getKey();
            if (!m.isItem()) continue;
            long have = pl.jobs.count(p, m);
            ItemStack it = item(m, "&f", fill(pl.msg.list("gui.btn.shopitem.lore"), "fiyat", pl.eco.fmt(en.getValue()), "adet", String.valueOf(have),
                    "toplam", pl.eco.fmt(have * en.getValue())));
            ItemMeta meta = it.getItemMeta();
            meta.displayName(Component.translatable(m.translationKey()).decoration(TextDecoration.ITALIC, false));
            it.setItemMeta(meta);
            h.inv.setItem(slot, it);
            h.ids[slot] = "m:" + m.name();
            slot++;
        }
        ItemStack g = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 45; i < 54; i++) h.inv.setItem(i, g);
        btn(h, 45, Material.ARROW, "back");
        btn(h, 47, Material.GOLD_INGOT, "gold", "kur", String.format(java.util.Locale.US, "%.2f", pl.eco.goldRate()));
        btn(h, 49, Material.CHEST, "sellall");
        btn(h, 53, Material.SUNFLOWER, "balance", "bakiye", pl.eco.fmt(pl.towns.res(p).balance));
        p.openInventory(h.inv);
    }


    // ------------------------------------------------------------------ izin menuleri
    private ItemStack permIcon(int i, boolean on) {
        Material[] mats = {Material.IRON_PICKAXE, Material.GRASS_BLOCK, Material.CHEST, Material.OAK_DOOR, Material.LEAD};
        String id = Model.PERM_IDS[i];
        String name = (on ? "&a✔ " : "&c✘ ") + pl.msg.raw("izin." + id + ".ad");
        List<String> lore = new ArrayList<>(pl.msg.list("izin." + id + ".lore"));
        lore.add("");
        lore.add(pl.msg.raw("izin.durum", "durum", pl.msg.raw(on ? "gui.acik" : "gui.kapali")));
        lore.add(pl.msg.raw("izin.tikla"));
        return item(mats[i], name, lore);
    }

    void openPerms(Player p) {
        Town t = pl.towns.townOf(p);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return; }
        if (!pl.towns.isMayor(t, p.getUniqueId())) { pl.msg.send(p, "izin.sadece-baskan"); return; }
        Holder h = create(Type.PERMS, 36, "gui.baslik.izin");
        background(h);
        h.inv.setItem(9, item(Material.LEATHER_CHESTPLATE, pl.msg.raw("izin.etiket.sakin"), List.of(pl.msg.raw("izin.etiket.lore"))));
        h.inv.setItem(18, item(Material.IRON_CHESTPLATE, pl.msg.raw("izin.etiket.yardimci"), List.of(pl.msg.raw("izin.etiket.lore"))));
        for (int i = 0; i < 5; i++) {
            int bit = 1 << i;
            h.inv.setItem(10 + i, permIcon(i, (t.permSakin & bit) != 0));
            h.ids[10 + i] = "s:" + bit;
            h.inv.setItem(19 + i, permIcon(i, (t.permYardimci & bit) != 0));
            h.ids[19 + i] = "y:" + bit;
        }
        h.inv.setItem(31, item(Material.PLAYER_HEAD, pl.msg.raw("izin.btn.uyeler.ad"), pl.msg.list("izin.btn.uyeler.lore")));
        h.ids[31] = "members";
        btn(h, 27, Material.ARROW, "back");
        p.openInventory(h.inv);
    }

    private void permsClick(Player p, String id) {
        Town t = pl.towns.townOf(p);
        if (t == null || !pl.towns.isMayor(t, p.getUniqueId())) { p.closeInventory(); return; }
        if (id.equals("back")) { open(p); return; }
        if (id.equals("members")) { later(() -> openMembers(p)); return; }
        int bit = Integer.parseInt(id.substring(2));
        if (id.startsWith("s:")) t.permSakin ^= bit; else t.permYardimci ^= bit;
        pl.towns.dirty(t);
        later(() -> openPerms(p));
    }

    void openMembers(Player p) {
        Town t = pl.towns.townOf(p);
        if (t == null || !pl.towns.isMayor(t, p.getUniqueId())) return;
        Holder h = create(Type.MEMBERS, 54, "gui.baslik.uyeler");
        ItemStack g = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 45; i < 54; i++) h.inv.setItem(i, g);
        int slot = 0;
        for (UUID id : t.members) {
            if (slot >= 45) break;
            if (id.equals(t.mayor)) continue;
            Resident m = pl.towns.residents.get(id);
            if (m == null) continue;
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) it.getItemMeta();
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
            meta.displayName(Messages.c("&f" + m.name).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Messages.c(pl.msg.raw("izin.uye.rutbe", "rutbe", pl.towns.rankLabel(t, m))).decoration(TextDecoration.ITALIC, false));
            lore.add(Messages.c(pl.msg.raw(m.perms >= 0 ? "izin.uye.ozel" : "izin.uye.varsayilan")).decoration(TextDecoration.ITALIC, false));
            lore.add(Messages.c(pl.msg.raw("izin.tikla")).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            it.setItemMeta(meta);
            h.inv.setItem(slot, it);
            h.ids[slot] = "m:" + id;
            slot++;
        }
        btn(h, 49, Material.ARROW, "back");
        p.openInventory(h.inv);
    }

    void openMemberPerms(Player p, UUID target) {
        Town t = pl.towns.townOf(p);
        Resident m = pl.towns.residents.get(target);
        if (t == null || m == null || !pl.towns.isMayor(t, p.getUniqueId()) || !t.key.equals(m.town)) return;
        Holder h = create(Type.MEMBERPERMS, 27, "gui.baslik.uyeizin");
        h.target = target;
        background(h);
        int mask = m.perms >= 0 ? m.perms : (m.rank == Model.Rank.YARDIMCI ? t.permYardimci : t.permSakin);
        h.inv.setItem(4, item(Material.NAME_TAG, "&f" + m.name, List.of(pl.msg.raw(m.perms >= 0 ? "izin.uye.ozel" : "izin.uye.varsayilan"))));
        for (int i = 0; i < 5; i++) {
            h.inv.setItem(10 + i, permIcon(i, (mask & (1 << i)) != 0));
            h.ids[10 + i] = "p:" + (1 << i);
        }
        h.inv.setItem(16, item(Material.BARRIER, pl.msg.raw("izin.btn.sifirla.ad"), pl.msg.list("izin.btn.sifirla.lore")));
        h.ids[16] = "reset";
        btn(h, 18, Material.ARROW, "back");
        p.openInventory(h.inv);
    }

    private void memberPermsClick(Player p, Holder h, String id) {
        Town t = pl.towns.townOf(p);
        Resident m = h.target == null ? null : pl.towns.residents.get(h.target);
        if (t == null || m == null || !pl.towns.isMayor(t, p.getUniqueId())) { p.closeInventory(); return; }
        UUID target = h.target;
        if (id.equals("back")) { later(() -> openMembers(p)); return; }
        if (id.equals("reset")) { m.perms = -1; pl.towns.dirty(m); later(() -> openMemberPerms(p, target)); return; }
        int bit = Integer.parseInt(id.substring(2));
        int base = m.perms >= 0 ? m.perms : (m.rank == Model.Rank.YARDIMCI ? t.permYardimci : t.permSakin);
        m.perms = base ^ bit;
        pl.towns.dirty(m);
        later(() -> openMemberPerms(p, target));
    }

    // ------------------------------------------------------------------ tiklama
    private void later(Runnable r) { Bukkit.getScheduler().runTask(pl, r); }

    private void run(Player p, String cmd) {
        p.closeInventory();
        later(() -> p.performCommand(cmd));
    }

    private void prompt(Player p, String commandPrefix, String msgKey) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), commandPrefix);
        pl.msg.send(p, msgKey);
    }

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
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) return;
        int s = e.getRawSlot();
        if (s < 0 || s >= 54 || h.ids[s] == null) return;
        String id = h.ids[s];
        p.playSound(p.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.6f, id.equals("back") ? 0.8f : 1.2f);
        switch (h.type) {
            case MAIN, NOTOWN -> main(p, id);
            case PERMS -> permsClick(p, id);
            case MEMBERS -> {
                if (id.equals("back")) later(() -> openPerms(p));
                else if (id.startsWith("m:")) { UUID u = UUID.fromString(id.substring(2)); later(() -> openMemberPerms(p, u)); }
            }
            case MEMBERPERMS -> memberPermsClick(p, h, id);
            case JOBS -> {
                if (id.equals("back")) open(p);
                else if (id.equals("job_leave")) { pl.jobs.setJob(p, null); later(() -> openJobs(p)); }
                else if (id.startsWith("job:")) { pl.jobs.setJob(p, id.substring(4)); later(() -> openJobs(p)); }
            }
            case BANK -> {
                if (id.equals("back")) open(p);
                else if (id.startsWith("d:")) { p.performCommand("town banka yatir " + id.substring(2)); later(() -> openBank(p)); }
                else if (id.startsWith("w:")) { p.performCommand("town banka cek " + id.substring(2)); later(() -> openBank(p)); }
                else if (id.equals("dall")) { pl.towns.deposit(p, pl.eco.bal(p.getUniqueId())); later(() -> openBank(p)); }
                else if (id.equals("wall")) { Town bt = pl.towns.townOf(p); if (bt != null) pl.towns.withdraw(p, bt.bank); later(() -> openBank(p)); }
                else if (id.equals("dcustom") || id.equals("wcustom")) {
                    boolean dep = id.equals("dcustom");
                    pl.prompt.ask(p, dep ? "&aBankaya kaç " + pl.eco.unit() + " yatıracaksın? &7(örn: 68, 1.5k, 2m)"
                            : "&cBankadan kaç " + pl.eco.unit() + " çekeceksin? &7(örn: 68, 1.5k, 2m)", txt -> {
                        long v = EconomyManager.parseAmount(txt.replace(pl.eco.unit(), "").trim());
                        if (v <= 0) { pl.msg.send(p, "ekonomi.gecersiz-miktar"); }
                        else if (dep) pl.towns.deposit(p, v); else pl.towns.withdraw(p, v);
                        openBank(p);
                    });
                }
            }
            case SHOP -> {
                if (id.equals("back")) open(p);
                else if (id.equals("gold")) { pl.eco.sellGold(p); later(() -> openShop(p)); }
                else if (id.equals("sellall")) { pl.jobs.sellEverything(p); later(() -> openShop(p)); }
                else if (id.startsWith("m:")) {
                    Material m = Material.matchMaterial(id.substring(2));
                    if (m != null) { pl.jobs.sellOne(p, m); later(() -> openShop(p)); }
                }
            }
        }
    }

    private void main(Player p, String id) {
        switch (id) {
            case "claim" -> run(p, "town claim");
            case "unclaim" -> run(p, "town unclaim");
            case "bank" -> later(() -> openBank(p));
            case "gold" -> run(p, "altinbozdur");
            case "job" -> later(() -> openJobs(p));
            case "invite" -> prompt(p, "town davet ", "gui.yaz-oyuncu");
            case "alarm" -> run(p, "town alarm");
            case "border" -> run(p, "town sinir");
            case "info" -> run(p, "town bilgi");
            case "shop" -> later(() -> openShop(p));
            case "map" -> run(p, "harita");
            case "spawn" -> run(p, "town spawn");
            case "izinler" -> later(() -> openPerms(p));
            case "magaza" -> run(p, "shop");
            case "rtp" -> run(p, "rtp");
            case "balance" -> run(p, "bakiye");
            case "nation" -> run(p, "nation bilgi");
            case "create" -> prompt(p, "town kur ", "gui.yaz-kasaba");
            case "close" -> p.closeInventory();
            default -> { }
        }
    }

    // ------------------------------------------------------------------ sohbetten girdi alma
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent e) {
        String prefix = prompts.remove(e.getPlayer().getUniqueId());
        if (prefix == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        later(() -> {
            if (text.isEmpty() || text.equalsIgnoreCase("iptal")) pl.msg.send(p, "gui.iptal");
            else p.performCommand(prefix + text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { prompts.remove(e.getPlayer().getUniqueId()); }
}
