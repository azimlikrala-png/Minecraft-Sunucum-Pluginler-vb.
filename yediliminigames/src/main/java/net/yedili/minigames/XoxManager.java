package net.yedili.minigames;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** XOX: menu, davetler, maclar, yapay zeka, istatistik. */
final class XoxManager implements Listener, CommandExecutor, TabCompleter {

    static final class Prefs {
        int size = 3;
        char sym = 'X'; // X, O veya R (rastgele)
        XoxAI.Diff diff = XoxAI.Diff.ORTA;
    }

    record Invite(UUID from, UUID to, int size, char sym, long expireAt) {}

    private final YediliMinigames pl;
    private final Map<UUID, XoxGame> games = new HashMap<>();
    private final Map<UUID, Prefs> prefs = new HashMap<>();
    private final Map<UUID, Map<UUID, Invite>> invites = new HashMap<>();
    private final Map<UUID, Long> forfeit = new HashMap<>();
    private final Random rnd = new Random();
    private File statsFile;
    private YamlConfiguration stats;

    XoxManager(YediliMinigames pl) {
        this.pl = pl;
    }

    void start() {
        statsFile = new File(pl.getDataFolder(), "xox-istatistik.yml");
        stats = YamlConfiguration.loadConfiguration(statsFile);
        Bukkit.getScheduler().runTaskTimer(pl, this::expireInvites, 20L, 20L);
    }

    void shutdown() {
        for (XoxGame g : new ArrayList<>(games.values())) {
            g.over = true;
            for (UUID id : g.views.keySet()) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.closeInventory();
            }
        }
        games.clear();
        saveStats();
    }

    // ---------------- ayar yardimcilari ----------------

    private Material xMat() { return Util.mat(pl.getConfig().getString("xox.x-materyal"), Material.BARRIER); }
    private Material oMat() { return Util.mat(pl.getConfig().getString("xox.o-materyal"), Material.HEART_OF_THE_SEA); }
    private Material emptyMat() { return Util.mat(pl.getConfig().getString("xox.bos-materyal"), Material.LIGHT_GRAY_STAINED_GLASS_PANE); }
    private int winLen(int n) { return Math.max(3, Math.min(n, pl.getConfig().getInt("xox.kazanma-uzunlugu." + n, n == 5 ? 4 : n))); }

    private List<Integer> sizes() {
        List<Integer> l = new ArrayList<>();
        for (int s : pl.getConfig().getIntegerList("xox.boyutlar")) if (s >= 3 && s <= 5) l.add(s);
        if (l.isEmpty()) l.addAll(List.of(3, 4, 5));
        return l;
    }

    private Prefs prefs(Player p) {
        return prefs.computeIfAbsent(p.getUniqueId(), k -> new Prefs());
    }

    private String symName(char s) {
        return s == 'X' ? "&c&lX" : s == 'O' ? "&9&lO" : "&e&lRastgele";
    }

    private Material symMat(char s) {
        return s == 'X' ? xMat() : s == 'O' ? oMat() : Material.NAME_TAG;
    }

    private ItemStack head(OfflinePlayer op, String name, List<String> lore) {
        ItemStack it = Util.item(Material.PLAYER_HEAD, name, lore);
        if (it.getItemMeta() instanceof SkullMeta sm) {
            sm.setOwningPlayer(op);
            it.setItemMeta(sm);
        }
        return it;
    }

    private String nameOf(UUID id) {
        if (id == null) return "Yapay Zeka";
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() == null ? "?" : op.getName();
    }

    // ---------------- ana menu ----------------

    void openMain(Player p) {
        XoxGame g = games.get(p.getUniqueId());
        if (g != null) {
            reopen(g, p);
            return;
        }
        MenuHolder h = new MenuHolder("xox-ana");
        h.inv = Bukkit.createInventory(h, 54, Util.c("&8&l✦ &c&lX&9&lO&c&lX &8&l✦"));
        h.click = e -> mainClick(e, h, p);
        renderMain(h, p);
        p.openInventory(h.inv);
        Util.snd(p, "block.chest.open", 0.6f, 1.3f);
    }

    private void renderMain(MenuHolder h, Player p) {
        Inventory inv = h.inv;
        Prefs pr = prefs(p);
        ItemStack pane = Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8 ");
        for (int i = 0; i < 54; i++) inv.setItem(i, pane);
        int k = winLen(pr.size);
        inv.setItem(11, head(p, "&b&lOyuncuya Meydan Oku",
                List.of("&7Bir oyuncuyu XOX'a davet et.", "", "&7Tahta: &f" + pr.size + "x" + pr.size,
                        "&7Sembolün: " + symName(pr.sym), "", "&e▶ Seçmek için tıkla!")));
        inv.setItem(15, Util.item(Material.REDSTONE_TORCH, "&d&lYapay Zekaya Karşı",
                "&7Bilgisayara karşı oyna.", "", "&7Zorluk: " + pr.diff.label, "&7Tahta: &f" + pr.size + "x" + pr.size,
                "&7Sembolün: " + symName(pr.sym), "", "&e▶ Başlamak için tıkla!"));
        inv.setItem(29, Util.item(Material.ITEM_FRAME, "&e&lTahta Boyutu: &f" + pr.size + "x" + pr.size,
                "&7Kazanmak için &f" + k + " &7taşı yan yana getir.", "", "&eSol tık: &7sonraki", "&eSağ tık: &7önceki"));
        inv.setItem(31, Util.item(symMat(pr.sym), "&e&lSembol: " + symName(pr.sym),
                "&7Hangi sembolle oynayacağını seç.", "&7(X her zaman ilk başlar)", "", "&eTıkla: &7değiştir"));
        inv.setItem(33, Util.item(Material.IRON_SWORD, "&e&lZorluk: " + pr.diff.label,
                "&7Yapay zeka seviyesi:", "&aKolay &8· &eOrta &8· &cZor &8· &4İmkansız", "", "&eSol tık: &7sonraki", "&eSağ tık: &7önceki"));
        inv.setItem(38, Util.item(Material.BOOK, "&6&lİstatistiklerin", statLines(p.getUniqueId())));
        int pending = invites.getOrDefault(p.getUniqueId(), Map.of()).size();
        ItemStack bell = Util.item(Material.BELL, "&a&lGelen İstekler &7(" + pending + ")",
                "&7Sana gönderilen XOX davetleri.", "", "&e▶ Görmek için tıkla!");
        inv.setItem(40, pending > 0 ? Util.glow(bell) : bell);
        inv.setItem(49, Util.item(Material.OAK_DOOR, "&c&lKapat"));
    }

    private void mainClick(InventoryClickEvent e, MenuHolder h, Player p) {
        Prefs pr = prefs(p);
        boolean right = e.isRightClick();
        switch (e.getSlot()) {
            case 11 -> openPlayers(p, 0);
            case 15 -> {
                p.closeInventory();
                startAi(p, pr.size, pr.diff, pr.sym);
            }
            case 29 -> {
                List<Integer> l = sizes();
                int i = l.indexOf(pr.size);
                i = right ? (i - 1 + l.size()) % l.size() : (i + 1) % l.size();
                pr.size = l.get(i);
                Util.snd(p, "ui.button.click", 0.7f, 1.2f);
                renderMain(h, p);
            }
            case 31 -> {
                pr.sym = pr.sym == 'X' ? 'O' : pr.sym == 'O' ? 'R' : 'X';
                Util.snd(p, "ui.button.click", 0.7f, 1.2f);
                renderMain(h, p);
            }
            case 33 -> {
                pr.diff = right ? pr.diff.prev() : pr.diff.next();
                Util.snd(p, "ui.button.click", 0.7f, 1.2f);
                renderMain(h, p);
            }
            case 40 -> openRequests(p);
            case 49 -> p.closeInventory();
            default -> { }
        }
    }

    // ---------------- oyuncu secme menusu ----------------

    private void openPlayers(Player p, int page) {
        MenuHolder h = new MenuHolder("xox-oyuncular");
        h.inv = Bukkit.createInventory(h, 54, Util.c("&8Oyuncu Seç"));
        List<Player> list = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p)) list.add(o);
        list.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        int pages = Math.max(1, (list.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        h.page = page;
        ItemStack pane = Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8 ");
        for (int i = 45; i < 54; i++) h.inv.setItem(i, pane);
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= list.size()) break;
            Player o = list.get(idx);
            boolean busy = games.containsKey(o.getUniqueId());
            h.inv.setItem(i, head(o, "&f" + o.getName(), List.of(busy ? "&cŞu an maçta." : "&e▶ Davet göndermek için tıkla!")));
            h.data.put(i, o.getUniqueId());
        }
        if (page > 0) h.inv.setItem(45, Util.item(Material.ARROW, "&e◀ Önceki sayfa"));
        if (page < pages - 1) h.inv.setItem(53, Util.item(Material.ARROW, "&eSonraki sayfa ▶"));
        h.inv.setItem(49, Util.item(Material.OAK_DOOR, "&c&lGeri"));
        final int pg = page;
        h.click = e -> {
            int s = e.getSlot();
            if (s == 45 && pg > 0) { openPlayers(p, pg - 1); return; }
            if (s == 53 && pg < pages - 1) { openPlayers(p, pg + 1); return; }
            if (s == 49) { openMain(p); return; }
            if (h.data.get(s) instanceof UUID id) {
                Player t = Bukkit.getPlayer(id);
                p.closeInventory();
                if (t == null) { pl.send(p, "xox-yok-oyuncu"); return; }
                Prefs pr = prefs(p);
                sendInvite(p, t, pr.size, pr.sym);
            }
        };
        p.openInventory(h.inv);
    }

    // ---------------- gelen istekler menusu ----------------

    private void openRequests(Player p) {
        MenuHolder h = new MenuHolder("xox-istekler");
        h.inv = Bukkit.createInventory(h, 54, Util.c("&8Gelen XOX İstekleri"));
        ItemStack pane = Util.item(Material.GRAY_STAINED_GLASS_PANE, "&8 ");
        for (int i = 45; i < 54; i++) h.inv.setItem(i, pane);
        int i = 0;
        long now = System.currentTimeMillis();
        for (Invite inv : invites.getOrDefault(p.getUniqueId(), Map.of()).values()) {
            if (i >= 45) break;
            long left = Math.max(0, (inv.expireAt() - now) / 1000);
            h.inv.setItem(i, head(Bukkit.getOfflinePlayer(inv.from()), "&f" + nameOf(inv.from()),
                    List.of("&7Tahta: &f" + inv.size() + "x" + inv.size(),
                            "&7Onun sembolü: " + symName(inv.sym()),
                            "&7Kalan süre: &e" + left + " sn", "",
                            "&aSol tık: &7kabul et", "&cSağ tık: &7reddet")));
            h.data.put(i, inv.from());
            i++;
        }
        h.inv.setItem(49, Util.item(Material.OAK_DOOR, "&c&lGeri"));
        h.click = e -> {
            int s = e.getSlot();
            if (s == 49) { openMain(p); return; }
            if (h.data.get(s) instanceof UUID from) {
                String name = nameOf(from);
                p.closeInventory();
                if (e.isRightClick()) decline(p, name);
                else accept(p, name);
            }
        };
        p.openInventory(h.inv);
    }

    // ---------------- davetler ----------------

    void sendInvite(Player from, Player to, int size, char sym) {
        if (from.equals(to)) { pl.send(from, "xox-kendine"); return; }
        if (games.containsKey(from.getUniqueId())) { pl.send(from, "xox-sen-mesgul"); return; }
        if (games.containsKey(to.getUniqueId())) { pl.send(from, "xox-mesgul", "oyuncu", to.getName()); return; }
        Map<UUID, Invite> map = invites.computeIfAbsent(to.getUniqueId(), k -> new HashMap<>());
        Invite old = map.get(from.getUniqueId());
        if (old != null && old.expireAt() > System.currentTimeMillis()) {
            pl.send(from, "xox-zaten-istek", "oyuncu", to.getName());
            return;
        }
        int secs = Math.max(5, pl.getConfig().getInt("xox.istek-suresi", 120));
        map.put(from.getUniqueId(), new Invite(from.getUniqueId(), to.getUniqueId(), size, sym,
                System.currentTimeMillis() + secs * 1000L));

        pl.send(from, "xox-istek-gonderildi", "oyuncu", to.getName(), "boyut", size + "x" + size, "sure", String.valueOf(secs));

        String text = pl.getConfig().getString("mesajlar.onek", "")
                + pl.msg("xox-istek-geldi", "oyuncu", from.getName(), "boyut", size + "x" + size, "sure", String.valueOf(secs));
        Component accept = Component.text("  [KABUL ET]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/xoxkabul " + from.getName()))
                .hoverEvent(HoverEvent.showText(Component.text("Kabul etmek için tıkla")));
        Component deny = Component.text("  [REDDET]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/xoxreddet " + from.getName()))
                .hoverEvent(HoverEvent.showText(Component.text("Reddetmek için tıkla")));
        to.sendMessage(Util.c(text).append(accept).append(deny));
        to.sendMessage(Util.c(pl.getConfig().getString("mesajlar.onek", "") + pl.msg("xox-istek-ipucu", "oyuncu", from.getName())));
        to.showTitle(Title.title(Util.c("&c&lX&9&lO&c&lX"), Util.c("&e" + from.getName() + " &7seni davet etti!")));
        Util.snd(to, "entity.experience_orb.pickup", 1f, 1.2f);
    }

    private Invite findInvite(Player target, String fromName) {
        Map<UUID, Invite> map = invites.get(target.getUniqueId());
        if (map == null || map.isEmpty()) return null;
        if (fromName == null) return map.size() == 1 ? map.values().iterator().next() : null;
        for (Invite i : map.values()) {
            if (nameOf(i.from()).equalsIgnoreCase(fromName)) return i;
        }
        return null;
    }

    void accept(Player target, String fromName) {
        Map<UUID, Invite> map = invites.get(target.getUniqueId());
        if (map == null || map.isEmpty()) { pl.send(target, "xox-istek-yok"); return; }
        Invite inv = findInvite(target, fromName);
        if (inv == null) {
            if (fromName == null && map.size() > 1) { openRequests(target); return; }
            pl.send(target, "xox-istek-yok");
            return;
        }
        map.remove(inv.from());
        Player from = Bukkit.getPlayer(inv.from());
        if (from == null) { pl.send(target, "xox-gonderen-cevrimdisi"); return; }
        if (games.containsKey(target.getUniqueId())) { pl.send(target, "xox-sen-mesgul"); return; }
        if (games.containsKey(from.getUniqueId())) { pl.send(target, "xox-mesgul", "oyuncu", from.getName()); return; }
        startPvp(from, target, inv);
    }

    void decline(Player target, String fromName) {
        Invite inv = findInvite(target, fromName);
        if (inv == null) { pl.send(target, "xox-istek-yok"); return; }
        invites.getOrDefault(target.getUniqueId(), new HashMap<>()).remove(inv.from());
        pl.send(target, "xox-reddettin", "oyuncu", nameOf(inv.from()));
        Player from = Bukkit.getPlayer(inv.from());
        if (from != null) pl.send(from, "xox-reddedildi", "oyuncu", target.getName());
    }

    private void expireInvites() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Map<UUID, Invite>>> it = invites.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Map<UUID, Invite>> en = it.next();
            Iterator<Invite> ii = en.getValue().values().iterator();
            while (ii.hasNext()) {
                Invite inv = ii.next();
                if (inv.expireAt() <= now) {
                    ii.remove();
                    Player from = Bukkit.getPlayer(inv.from());
                    Player to = Bukkit.getPlayer(inv.to());
                    if (from != null) pl.send(from, "xox-istek-doldu-gonderen", "oyuncu", nameOf(inv.to()));
                    if (to != null) pl.send(to, "xox-istek-doldu-alan", "oyuncu", nameOf(inv.from()));
                }
            }
            if (en.getValue().isEmpty()) it.remove();
        }
    }

    private void clearInvites(UUID id) {
        invites.remove(id);
        for (Map<UUID, Invite> m : invites.values()) m.remove(id);
    }

    // ---------------- mac baslatma ----------------

    private void startPvp(Player from, Player to, Invite inv) {
        char sym = inv.sym() == 'R' ? (rnd.nextBoolean() ? 'X' : 'O') : inv.sym();
        UUID x = sym == 'X' ? from.getUniqueId() : to.getUniqueId();
        UUID o = sym == 'X' ? to.getUniqueId() : from.getUniqueId();
        XoxGame g = new XoxGame(inv.size(), winLen(inv.size()), x, o, null);
        games.put(x, g);
        games.put(o, g);
        clearInvites(from.getUniqueId());
        clearInvites(to.getUniqueId());
        for (Player p : new Player[]{from, to}) {
            pl.send(p, "xox-basladi", "rakip", p.equals(from) ? to.getName() : from.getName(), "boyut", g.n + "x" + g.n);
            pl.send(p, g.symbolOf(p.getUniqueId()) == 'X' ? "xox-sen-x" : "xox-sen-o");
            openBoard(g, p);
        }
    }

    void startAi(Player p, int size, XoxAI.Diff diff, char sym) {
        if (games.containsKey(p.getUniqueId())) { reopen(games.get(p.getUniqueId()), p); return; }
        char s = sym == 'R' ? (rnd.nextBoolean() ? 'X' : 'O') : sym;
        UUID id = p.getUniqueId();
        XoxGame g = new XoxGame(size, winLen(size), s == 'X' ? id : null, s == 'O' ? id : null, diff);
        games.put(id, g);
        clearInvites(id);
        pl.send(p, "xox-ai-basladi", "zorluk", diff.label, "boyut", size + "x" + size);
        pl.send(p, s == 'X' ? "xox-sen-x" : "xox-sen-o");
        openBoard(g, p);
        if (g.aiTurn()) scheduleAi(g);
    }

    // ---------------- tahta arayuzu ----------------

    private void openBoard(XoxGame g, Player p) {
        MenuHolder h = new MenuHolder("xox-oyun");
        String opp = g.vsAi() ? "Yapay Zeka &7(" + g.diff.label + "&7)" : nameOf(g.opponentOf(p.getUniqueId()));
        h.inv = Bukkit.createInventory(h, 54, Util.c(pl.msg("oyun-baslik", "rakip", opp, "boyut", g.n + "x" + g.n)));
        final Inventory inv = h.inv;
        h.click = e -> {
            if (e.getWhoClicked() instanceof Player pp) gameClick(g, pp, e.getSlot());
        };
        h.close = e -> onBoardClose(g, e, inv);
        g.views.put(p.getUniqueId(), inv);
        renderFor(g, p);
        p.openInventory(inv);
    }

    private void reopen(XoxGame g, Player p) {
        Inventory inv = g.views.get(p.getUniqueId());
        if (inv == null) { openBoard(g, p); return; }
        if (p.getOpenInventory().getTopInventory() != inv) p.openInventory(inv);
    }

    private void onBoardClose(XoxGame g, InventoryCloseEvent e, Inventory inv) {
        if (g.over || !(e.getPlayer() instanceof Player p)) return;
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            if (!p.isOnline() || g.over || games.get(p.getUniqueId()) != g) return;
            if (p.getOpenInventory().getTopInventory() == inv) return;
            p.openInventory(inv);
        }, 1L);
    }

    private void renderAll(XoxGame g) {
        for (UUID id : g.views.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) renderFor(g, p);
        }
    }

    private void renderFor(XoxGame g, Player p) {
        Inventory inv = g.views.get(p.getUniqueId());
        if (inv == null) return;
        char my = g.symbolOf(p.getUniqueId());
        ItemStack bg = Util.item(Material.BLACK_STAINED_GLASS_PANE, "&0 ");
        for (int i = 0; i < 54; i++) inv.setItem(i, bg);
        int rowOff = (5 - g.n) / 2, colOff = (9 - g.n) / 2;
        java.util.Set<Integer> win = new java.util.HashSet<>();
        if (g.winLine != null) for (int w : g.winLine) win.add(w);
        for (int pos = 0; pos < g.b.length; pos++) {
            int slot = (rowOff + pos / g.n) * 9 + colOff + pos % g.n;
            ItemStack it;
            if (g.b[pos] == 'X') it = Util.item(xMat(), "&c&lX");
            else if (g.b[pos] == 'O') it = Util.item(oMat(), "&9&lO");
            else it = Util.item(emptyMat(), g.over ? "&8 " : "&7Boş", g.over ? new String[0] : new String[]{"&aTıkla!"});
            if (win.contains(pos)) Util.glow(it);
            inv.setItem(slot, it);
        }
        inv.setItem(45, Util.item(Material.DARK_OAK_DOOR, "&c&lTeslim Ol", "&7Maçı bırakırsan kaybedersin.", "&7Onaylamak için 2 kez tıkla."));
        inv.setItem(48, Util.item(symMat(my), "&7Sen: " + symName(my)));
        String opp = g.vsAi() ? "Yapay Zeka (" + g.diff.name() + ")" : nameOf(g.opponentOf(p.getUniqueId()));
        inv.setItem(50, Util.item(Material.PAPER, "&7Rakip: &f" + opp));
        inv.setItem(53, Util.item(Material.ITEM_FRAME, "&e" + g.n + "x" + g.n, "&7Kazanmak için &f" + g.k + " &7taş yan yana."));
        if (g.over) {
            if (g.winner == 0) inv.setItem(49, Util.item(Material.GRAY_DYE, "&e&lBERABERE!"));
            else if (g.winner == my) inv.setItem(49, Util.glow(Util.item(Material.EMERALD, "&a&lKAZANDIN!")));
            else inv.setItem(49, Util.item(Material.REDSTONE, "&c&lKAYBETTİN!"));
        } else if (g.turn == my) {
            inv.setItem(49, Util.item(symMat(g.turn), "&a&lSıra sende!", "&7Bir kutuya tıkla."));
        } else {
            inv.setItem(49, Util.item(symMat(g.turn), "&e&lRakibin sırası...", g.vsAi() ? "&7Yapay zeka düşünüyor." : "&7Bekle."));
        }
    }

    private void gameClick(XoxGame g, Player p, int slot) {
        if (g.over) return;
        if (slot == 45) {
            long now = System.currentTimeMillis();
            Long last = forfeit.get(p.getUniqueId());
            if (last != null && now - last < 5000) {
                forfeit.remove(p.getUniqueId());
                char opp = g.symbolOf(p.getUniqueId()) == 'X' ? 'O' : 'X';
                finish(g, opp, null, null);
            } else {
                forfeit.put(p.getUniqueId(), now);
                p.sendActionBar(Util.c(pl.msg("xox-teslim-onay")));
                Util.snd(p, "ui.button.click", 0.7f, 0.8f);
            }
            return;
        }
        int rowOff = (5 - g.n) / 2, colOff = (9 - g.n) / 2;
        int r = slot / 9, c = slot % 9;
        if (r < rowOff || r >= rowOff + g.n || c < colOff || c >= colOff + g.n) return;
        int pos = (r - rowOff) * g.n + (c - colOff);
        char my = g.symbolOf(p.getUniqueId());
        if (my == 0 || g.turn != my || g.thinking) {
            Util.snd(p, "entity.villager.no", 0.5f, 1f);
            return;
        }
        if (g.b[pos] != 0) {
            Util.snd(p, "entity.villager.no", 0.5f, 1f);
            return;
        }
        place(g, pos);
    }

    private void place(XoxGame g, int pos) {
        char s = g.turn;
        g.b[pos] = s;
        g.lastMove = pos;
        for (UUID id : g.views.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) Util.snd(p, "block.note_block.hat", 0.8f, s == 'X' ? 1.4f : 1.0f);
        }
        int[] line = XoxAI.lineAt(g.b, g.n, g.k, pos, s);
        if (line != null) { finish(g, s, line, null); return; }
        boolean full = true;
        for (char ch : g.b) if (ch == 0) { full = false; break; }
        if (full) { finish(g, (char) 0, null, null); return; }
        g.turn = s == 'X' ? 'O' : 'X';
        renderAll(g);
        if (g.aiTurn()) scheduleAi(g);
    }

    private void scheduleAi(XoxGame g) {
        g.thinking = true;
        final char[] copy = g.b.clone();
        final XoxAI ai = new XoxAI(g.n, g.k, g.aiSymbol());
        final XoxAI.Diff diff = g.diff;
        final UUID human = g.x == null ? g.o : g.x;
        long delay = Math.max(1, pl.getConfig().getInt("xox.ai-gecikme-tick", 15));
        Bukkit.getScheduler().runTaskAsynchronously(pl, () -> {
            int pos;
            try {
                pos = ai.pick(copy, diff);
            } catch (Exception ex) {
                pos = -1;
            }
            final int result = pos;
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                g.thinking = false;
                if (g.over || games.get(human) != g) return;
                int p = result;
                if (p < 0 || p >= g.b.length || g.b[p] != 0) {
                    for (int i = 0; i < g.b.length; i++) if (g.b[i] == 0) { p = i; break; }
                }
                if (p >= 0 && g.b[p] == 0) place(g, p);
            }, delay);
        });
    }

    // ---------------- mac sonu ----------------

    private void finish(XoxGame g, char winner, int[] line, String note) {
        if (g.over) return;
        g.over = true;
        g.thinking = false;
        g.winner = winner;
        g.winLine = line;
        if (g.x != null) games.remove(g.x, g);
        if (g.o != null) games.remove(g.o, g);

        for (UUID id : new ArrayList<>(g.views.keySet())) {
            Player p = Bukkit.getPlayer(id);
            char my = g.symbolOf(id);
            String pre = g.vsAi() ? "ai" : "";
            if (winner == 0) {
                addStat(id, pre + "d");
                if (p != null) {
                    pl.send(p, "xox-berabere");
                    p.showTitle(Title.title(Util.c("&e&lBERABERE!"), Util.c("&7Kimse kazanamadı.")));
                    Util.snd(p, "block.note_block.chime", 1f, 1f);
                }
            } else if (winner == my) {
                addStat(id, pre + "w");
                if (p != null) {
                    pl.send(p, "xox-kazandin");
                    if (note != null) p.sendMessage(Util.c(pl.getConfig().getString("mesajlar.onek", "") + note));
                    p.showTitle(Title.title(Util.c("&a&lKAZANDIN!"), Util.c("&7Tebrikler!")));
                    Util.snd(p, "entity.player.levelup", 1f, 1f);
                }
            } else {
                addStat(id, pre + "l");
                if (p != null) {
                    pl.send(p, "xox-kaybettin");
                    p.showTitle(Title.title(Util.c("&c&lKAYBETTİN!"), Util.c("&7Bir dahaki sefere!")));
                    Util.snd(p, "block.note_block.bass", 1f, 0.7f);
                }
            }
        }
        saveStats();
        renderAll(g);
        final Map<UUID, Inventory> views = new HashMap<>(g.views);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            for (Map.Entry<UUID, Inventory> en : views.entrySet()) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p != null && p.getOpenInventory().getTopInventory() == en.getValue()) p.closeInventory();
            }
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        forfeit.remove(id);
        clearInvites(id);
        XoxGame g = games.get(id);
        if (g == null) return;
        if (g.vsAi()) {
            g.over = true;
            games.remove(id);
            return;
        }
        char opp = g.symbolOf(id) == 'X' ? 'O' : 'X';
        finish(g, opp, null, pl.msg("xox-rakip-ayrildi", "oyuncu", e.getPlayer().getName()));
    }

    // ---------------- istatistik ----------------

    private void addStat(UUID id, String key) {
        String path = id + "." + key;
        stats.set(path, stats.getInt(path, 0) + 1);
    }

    private void saveStats() {
        try {
            stats.save(statsFile);
        } catch (IOException ex) {
            pl.getLogger().warning("XOX istatistikleri kaydedilemedi: " + ex.getMessage());
        }
    }

    private List<String> statLines(UUID id) {
        String b = id.toString();
        return List.of(
                "&7Oyunculara karşı:",
                "&a  Galibiyet: &f" + stats.getInt(b + ".w", 0),
                "&c  Mağlubiyet: &f" + stats.getInt(b + ".l", 0),
                "&e  Beraberlik: &f" + stats.getInt(b + ".d", 0),
                "",
                "&7Yapay zekaya karşı:",
                "&a  Galibiyet: &f" + stats.getInt(b + ".aiw", 0),
                "&c  Mağlubiyet: &f" + stats.getInt(b + ".ail", 0),
                "&e  Beraberlik: &f" + stats.getInt(b + ".aid", 0));
    }

    // ---------------- komutlar ----------------

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) {
            s.sendMessage("Bu komut sadece oyuncular içindir.");
            return true;
        }
        String n = cmd.getName().toLowerCase();
        if (n.equals("xoxkabul")) { accept(p, a.length > 0 ? a[0] : null); return true; }
        if (n.equals("xoxreddet")) { decline(p, a.length > 0 ? a[0] : null); return true; }
        if (a.length == 0) { openMain(p); return true; }
        switch (a[0].toLowerCase()) {
            case "kabul" -> accept(p, a.length > 1 ? a[1] : null);
            case "reddet" -> decline(p, a.length > 1 ? a[1] : null);
            case "istatistik" -> {
                p.sendMessage(Util.c("&6&lXOX İstatistiklerin"));
                for (String l : statLines(p.getUniqueId())) p.sendMessage(Util.c(l));
            }
            case "davet" -> {
                if (a.length < 2) { p.sendMessage(Util.c("&c/xox davet <oyuncu> [3|4|5]")); return true; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { pl.send(p, "xox-yok-oyuncu"); return true; }
                Prefs pr = prefs(p);
                int size = pr.size;
                if (a.length > 2) {
                    Integer sz = parseSize(a[2]);
                    if (sz == null) { pl.send(p, "xox-bilinmeyen-boyut"); return true; }
                    size = sz;
                }
                sendInvite(p, t, size, pr.sym);
            }
            case "ai", "yz" -> {
                Prefs pr = prefs(p);
                XoxAI.Diff d = pr.diff;
                int size = pr.size;
                if (a.length > 1) {
                    d = XoxAI.Diff.parse(a[1]);
                    if (d == null) { pl.send(p, "xox-bilinmeyen-zorluk"); return true; }
                }
                if (a.length > 2) {
                    Integer sz = parseSize(a[2]);
                    if (sz == null) { pl.send(p, "xox-bilinmeyen-boyut"); return true; }
                    size = sz;
                }
                startAi(p, size, d, pr.sym);
            }
            default -> openMain(p);
        }
        return true;
    }

    private Integer parseSize(String s) {
        try {
            int v = Integer.parseInt(s.replace("x", "").trim());
            return sizes().contains(v) ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        String n = cmd.getName().toLowerCase();
        if (n.equals("xoxkabul") || n.equals("xoxreddet")) {
            if (a.length == 1 && s instanceof Player p) {
                for (Invite i : invites.getOrDefault(p.getUniqueId(), Map.of()).values()) out.add(nameOf(i.from()));
            }
            return filter(out, a[a.length - 1]);
        }
        if (a.length == 1) {
            out.addAll(List.of("davet", "ai", "kabul", "reddet", "istatistik"));
        } else if (a.length == 2 && a[0].equalsIgnoreCase("davet")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (a.length == 2 && (a[0].equalsIgnoreCase("ai") || a[0].equalsIgnoreCase("yz"))) {
            out.addAll(List.of("kolay", "orta", "zor", "imkansiz"));
        } else if (a.length == 3) {
            for (int sz : sizes()) out.add(String.valueOf(sz));
        }
        return filter(out, a[a.length - 1]);
    }

    private List<String> filter(List<String> in, String start) {
        List<String> r = new ArrayList<>();
        for (String x : in) if (x.toLowerCase().startsWith(start.toLowerCase())) r.add(x);
        return r;
    }
}
