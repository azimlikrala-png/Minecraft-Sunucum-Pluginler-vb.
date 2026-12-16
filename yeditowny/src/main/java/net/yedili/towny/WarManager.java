package net.yedili.towny;

import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import net.yedili.towny.Model.War;
import net.kyori.adventure.text.event.ClickEvent;
import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.ChunkKey;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;

/** Kasabalar arasi savas: ilan, sure, bitis ve Neon/SQLite "active_wars" tablosu (web sitesi icin). */
final class WarManager implements Listener {
    private final YediliTowny pl;
    final Map<String, War> wars = new LinkedHashMap<>();
    private final Map<String, Long> lastEnd = new HashMap<>();

    /** Savas teklifi: anahtar = savunan kasaba. Kabul edilmezse savas baslamaz. */
    private record Offer(String attacker, long expires) { }
    private final Map<String, Offer> offers = new HashMap<>();

    WarManager(YediliTowny pl) { this.pl = pl; }

    void load() {
        pl.db.query("SELECT id,saldiran_kasaba,savunan_kasaba,baslangic_zamani,bitis_zamani FROM active_wars WHERE durum='DEVAM_EDIYOR'", rs -> {
            War w = new War(rs.getString(1), Model.key(rs.getString(2)), Model.key(rs.getString(3)), rs.getLong(4), rs.getLong(5));
            wars.put(w.id, w);
        });
    }

    War warOf(String townKey) {
        for (War w : wars.values()) if (w.attacker.equals(townKey) || w.defender.equals(townKey)) return w;
        return null;
    }

    boolean areAtWar(String a, String b) {
        if (a == null || b == null) return false;
        for (War w : wars.values()) {
            if ((w.attacker.equals(a) && w.defender.equals(b)) || (w.attacker.equals(b) && w.defender.equals(a))) return true;
        }
        return false;
    }

    /** Verilen kasaba herhangi bir savasta mi? */
    boolean inWar(String townKey) { return warOf(townKey) != null; }

    boolean declare(Player p, String targetName) {
        Resident r = pl.towns.res(p);
        Town t = pl.towns.townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!pl.towns.isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        Town target = pl.towns.find(targetName);
        if (target == null) { pl.msg.send(p, "kasaba.bulunamadi", "kasaba", targetName); return false; }
        if (target.key.equals(t.key)) { pl.msg.send(p, "savas.kendine"); return false; }
        if (t.ruined) { pl.msg.send(p, "harabe.islem-yok"); return false; }
        if (t.nation != null && t.nation.equals(target.nation)) { pl.msg.send(p, "savas.ayni-ulus"); return false; }
        if (warOf(t.key) != null || warOf(target.key) != null) { pl.msg.send(p, "savas.zaten-savasta"); return false; }
        long cd = pl.getConfig().getLong("savas.bekleme-dakika", 30) * 60_000L;
        Long le = lastEnd.get(t.key);
        if (le != null && System.currentTimeMillis() - le < cd) {
            long left = (cd - (System.currentTimeMillis() - le) + 59_999) / 60_000;
            pl.msg.send(p, "savas.bekleme", "dakika", String.valueOf(left));
            return false;
        }
        if (offers.containsKey(target.key)) {
            Offer o = offers.get(target.key);
            if (o.expires() > System.currentTimeMillis()) { pl.msg.send(p, "savas.teklif-var"); return false; }
        }
        if (cornered(t, target)) {
            // arada bosluk kalmamis: karsi tarafin onayi gerekmez
            start(t, target, "savas.ilan-zorunlu");
            return true;
        }
        long sec = pl.getConfig().getLong("savas.kabul-suresi-saniye", 120);
        offers.put(target.key, new Offer(t.key, System.currentTimeMillis() + sec * 1000L));
        pl.msg.send(p, "savas.teklif-gonderildi", "kasaba", target.name, "saniye", String.valueOf(sec));
        for (Player op : pl.towns.online(target)) {
            Resident orr = pl.towns.res(op);
            if (!pl.towns.isStaff(orr)) continue;
            pl.msg.send(op, "savas.teklif-geldi", "kasaba", t.name, "saniye", String.valueOf(sec));
            Component yes = Messages.c(pl.msg.raw("savas.dugme-kabul")).clickEvent(ClickEvent.runCommand("/town savaskabul"));
            Component no = Messages.c(pl.msg.raw("savas.dugme-red")).clickEvent(ClickEvent.runCommand("/town savasred"));
            op.sendMessage(Messages.c(pl.msg.prefix).append(yes).append(Component.text("   ")).append(no));
        }
        return true;
    }

    /** Savunan taraf kabul eder: savas baslar. */
    boolean accept(Player p) {
        Resident r = pl.towns.res(p);
        Town t = pl.towns.townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        Offer o = offers.get(t.key);
        if (o == null || o.expires() < System.currentTimeMillis()) { offers.remove(t.key); pl.msg.send(p, "savas.teklif-yok"); return false; }
        if (!pl.towns.isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Town a = pl.towns.towns.get(o.attacker());
        offers.remove(t.key);
        if (a == null) { pl.msg.send(p, "savas.teklif-yok"); return false; }
        if (warOf(a.key) != null || warOf(t.key) != null) { pl.msg.send(p, "savas.zaten-savasta"); return false; }
        start(a, t, "savas.ilan");
        return true;
    }

    boolean decline(Player p) {
        Resident r = pl.towns.res(p);
        Town t = pl.towns.townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        Offer o = offers.get(t.key);
        if (o == null) { pl.msg.send(p, "savas.teklif-yok"); return false; }
        if (!pl.towns.isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        offers.remove(t.key);
        Town a = pl.towns.towns.get(o.attacker());
        pl.msg.send(p, "savas.reddettin");
        if (a != null) pl.towns.notifyTown(a, "savas.reddedildi", "kasaba", t.name);
        return true;
    }

    /** Iki kasabanin araziler arasi mesafe cok azsa (biri digerinin dibine gelmis) savas zorunlu/serbest olur. */
    boolean cornered(Town a, Town b) {
        int dist = pl.getConfig().getInt("savas.serbest-mesafe-chunk", 4);
        if (dist < 0) return false;
        List<ChunkKey> ca = new ArrayList<>(), cb = new ArrayList<>();
        for (Claim c : pl.towns.claims.values()) {
            if (c.town.equals(a.key)) ca.add(c.key);
            else if (c.town.equals(b.key)) cb.add(c.key);
        }
        for (ChunkKey x : ca) for (ChunkKey y : cb) {
            if (!x.world().equals(y.world())) continue;
            if (Math.max(Math.abs(x.x() - y.x()), Math.abs(x.z() - y.z())) <= dist) return true;
        }
        return false;
    }

    private void start(Town t, Town target, String announceKey) {
        long now = System.currentTimeMillis();
        long end = now + pl.getConfig().getLong("savas.sure-dakika", 60) * 60_000L;
        War w = new War(UUID.randomUUID().toString(), t.key, target.key, now, end);
        wars.put(w.id, w);
        pl.db.update("INSERT INTO active_wars(id,saldiran_kasaba,savunan_kasaba,baslangic_zamani,bitis_zamani,durum) VALUES(?,?,?,?,?,?)",
                w.id, t.name, target.name, now, end, "DEVAM_EDIYOR");
        pl.towns.broadcast(announceKey, "saldiran", t.name, "savunan", target.name,
                "dakika", String.valueOf(pl.getConfig().getLong("savas.sure-dakika", 60)));
        pl.map.markDirty();
        warStartEffects(w, t, target);
    }

    // ------------------------------------------------------------------ efektler
    private boolean sounds() { return pl.getConfig().getBoolean("savas.ses", true); }

    private void snd(Iterable<Player> ps, Sound s, float vol, float pitch) {
        if (!sounds()) return;
        for (Player p : ps) p.playSound(p.getLocation(), s, vol, pitch);
    }

    private List<Player> participants(War w) {
        List<Player> out = new ArrayList<>();
        Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
        if (a != null) out.addAll(pl.towns.online(a));
        if (d != null) out.addAll(pl.towns.online(d));
        return out;
    }

    private void warStartEffects(War w, Town a, Town d) {
        long min = pl.getConfig().getLong("savas.sure-dakika", 30);
        List<Player> ps = participants(w);
        for (Player p : ps) {
            p.showTitle(Title.title(Messages.c(pl.msg.raw("savas.baslik")),
                    Messages.c(pl.msg.raw("savas.altbaslik", "saldiran", a.name, "savunan", d.name, "dakika", String.valueOf(min))),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            pl.msg.sendRaw(p, "savas.isinlan-mesaj");
            Component btn = Messages.c(pl.msg.prefix).append(Messages.c(pl.msg.raw("savas.isinlan-dugme"))
                    .clickEvent(ClickEvent.runCommand("/town savasisinlan")));
            p.sendMessage(btn);
        }
        snd(ps, Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
        snd(ps, Sound.ENTITY_WITHER_SPAWN, 0.5f, 1.2f);
        // herkes uzaktan boru sesi duyar (yumusak)
        if (sounds()) for (Player p : Bukkit.getOnlinePlayers()) if (!ps.contains(p)) p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 0.25f, 0.8f);
        updateBars();
    }

    // ------------------------------------------------------------------ ust bar
    private final Map<String, BossBar> bars = new HashMap<>();
    private final Map<String, Set<UUID>> barViewers = new HashMap<>();
    private final Set<String> warnedKeys = new HashSet<>();

    static String fmtTime(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return String.format("%02d:%02d", s / 60, s % 60);
    }

    void updateBars() {
        boolean show = pl.getConfig().getBoolean("savas.bar", true);
        long now = System.currentTimeMillis();
        for (War w : wars.values()) {
            Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
            if (a == null || d == null) continue;
            long total = Math.max(1, w.end - w.start), left = Math.max(0, w.end - now);
            String text = pl.msg.raw("savas.bar", "saldiran", a.name, "savunan", d.name, "a", String.valueOf(w.atkKills),
                    "d", String.valueOf(w.defKills), "kalan", fmtTime(left));
            List<Player> ps = participants(w);
            if (show) {
                BossBar bar = bars.computeIfAbsent(w.id, k -> BossBar.bossBar(Component.empty(), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS));
                bar.name(Messages.c(text));
                bar.progress(Math.min(1f, Math.max(0f, (float) left / total)));
                bar.color(BossBar.Color.RED);
                Set<UUID> seen = barViewers.computeIfAbsent(w.id, k -> new HashSet<>());
                Set<UUID> cur = new HashSet<>();
                for (Player p : ps) { cur.add(p.getUniqueId()); if (seen.add(p.getUniqueId())) p.showBossBar(bar); }
                for (UUID u : new ArrayList<>(seen)) if (!cur.contains(u)) {
                    Player p = Bukkit.getPlayer(u);
                    if (p != null) p.hideBossBar(bar);
                    seen.remove(u);
                }
            }
            // uyarilar ve son 10 sn geri sayim
            long leftSec = left / 1000;
            for (int ws : pl.getConfig().getIntegerList("savas.uyari-saniyeler")) {
                if (leftSec <= ws && leftSec > ws - 5 && warnedKeys.add(w.id + ":" + ws)) {
                    for (Player p : ps) pl.msg.send(p, "savas.uyari", "kalan", fmtTime(left));
                    snd(ps, Sound.BLOCK_BELL_USE, 1f, 1f);
                }
            }
            if (leftSec <= 10 && leftSec > 0) snd(ps, Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.0f + (10 - leftSec) * 0.07f);
        }
        // biten savaslarin barlarini temizle
        for (String id : new ArrayList<>(bars.keySet())) if (!wars.containsKey(id)) hideBar(id);
    }

    private void hideBar(String id) {
        BossBar bar = bars.remove(id);
        Set<UUID> seen = barViewers.remove(id);
        if (bar != null && seen != null) for (UUID u : seen) { Player p = Bukkit.getPlayer(u); if (p != null) p.hideBossBar(bar); }
        warnedKeys.removeIf(k -> k.startsWith(id + ":"));
    }

    // ------------------------------------------------------------------ cepheye isinlanma
    /** /town savasisinlan : savastaki kasaba uyesini rakip kasabanin yakinina isinlar (5 sn, hareket edersen iptal). */
    void frontTeleport(Player p) {
        Town mine = pl.towns.townOf(p);
        War w = mine == null ? null : warOf(mine.key);
        if (w == null) { pl.msg.send(p, "savas.isinlan-yok"); return; }
        Town enemy = pl.towns.towns.get(w.attacker.equals(mine.key) ? w.defender : w.attacker);
        Location dest = enemy == null ? null : frontSpot(enemy, mine);
        if (dest == null) { pl.msg.send(p, "savas.isinlan-yer-yok"); return; }
        pl.rtp.warTeleport(p, dest);
    }

    private Location frontSpot(Town enemy, Town mine) {
        World wd = Bukkit.getWorld(enemy.homeWorld);
        if (wd == null) return null;
        double cx = enemy.homeX * 16 + 8, cz = enemy.homeZ * 16 + 8;
        double dirx = 1, dirz = 0;
        if (mine.homeWorld.equals(enemy.homeWorld)) {
            double dx = (mine.homeX * 16 + 8) - cx, dz = (mine.homeZ * 16 + 8) - cz;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 1) { dirx = dx / len; dirz = dz / len; }
        }
        double dist = pl.getConfig().getDouble("savas.isinlanma-mesafe", 40);
        double base = Math.atan2(dirz, dirx);
        for (int i = 0; i < 16; i++) {
            double ang = base + (i % 2 == 0 ? 1 : -1) * (i / 2) * 0.4;
            double r = dist + (i / 4) * 8;
            int x = (int) Math.round(cx + Math.cos(ang) * r), z = (int) Math.round(cz + Math.sin(ang) * r);
            Block b = wd.getHighestBlockAt(x, z);
            Material m = b.getType();
            if (b.isLiquid() || m == Material.LAVA || m == Material.WATER || m == Material.MAGMA_BLOCK || m == Material.CACTUS
                    || m == Material.FIRE || m == Material.POWDER_SNOW || m == Material.BEDROCK && b.getY() < 5) continue;
            return new Location(wd, x + 0.5, b.getY() + 1.0, z + 0.5);
        }
        return null;
    }

    /** Savas sirasinda oldurme sayilir; savas sonunda yeterince ustun gelen taraf kasabayi fetheder. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity(), k = v.getKiller();
        if (k == null) return;
        Resident rv = pl.towns.residents.get(v.getUniqueId()), rk = pl.towns.residents.get(k.getUniqueId());
        if (rv == null || rk == null || rv.town == null || rk.town == null) return;
        for (War w : wars.values()) {
            boolean atk = w.attacker.equals(rk.town) && w.defender.equals(rv.town);
            boolean def = w.defender.equals(rk.town) && w.attacker.equals(rv.town);
            if (!atk && !def) continue;
            if (atk) w.atkKills++; else w.defKills++;
            addStat("pk:" + k.getUniqueId());
            if (sounds()) {
                k.playSound(k.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
                k.playSound(k.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f);
                v.playSound(v.getLocation(), Sound.ENTITY_WITHER_HURT, 0.5f, 1.3f);
            }
            Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
            if (a != null) pl.towns.notifyTown(a, "savas.skor", "saldiran", a.name, "savunan", d == null ? "?" : d.name,
                    "a", String.valueOf(w.atkKills), "d", String.valueOf(w.defKills));
            if (d != null) pl.towns.notifyTown(d, "savas.skor", "saldiran", a == null ? "?" : a.name, "savunan", d.name,
                    "a", String.valueOf(w.atkKills), "d", String.valueOf(w.defKills));
            return;
        }
    }

    /** Kazanan belirtilmeden biten savas (yonetici): kazanan yok. */
    void end(War w, String reasonKey) { finish(w, reasonKey, null, false); }

    private void addStat(String k) { pl.towns.setStat(k, pl.towns.stat(k, 0) + 1); }

    /**
     * Savasi bitirir. winner = kazanan kasaba (null = kazanan yok/berabere). destroyed: kazanan rakibin yikilmasiyla kazandi.
     * reasonKey sadece kazanan yoksa duyuru icin kullanilir.
     */
    private void finish(War w, String reasonKey, Town winner, boolean destroyed) {
        if (wars.remove(w.id) == null) return;
        long now = System.currentTimeMillis();
        lastEnd.put(w.attacker, now);
        lastEnd.put(w.defender, now);
        Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
        String an = a == null ? w.attacker : a.name, dn = d == null ? w.defender : d.name;
        String as = String.valueOf(w.atkKills), ds = String.valueOf(w.defKills);
        hideBar(w.id);

        Town lose = winner == null ? null : (winner == a ? d : a);
        boolean conquer = false;
        if (winner != null && !destroyed && lose != null && pl.getConfig().getBoolean("savas.fetih-aktif", true)) {
            int min = pl.getConfig().getInt("savas.fetih-min-olum", 10);
            double ratio = pl.getConfig().getDouble("savas.fetih-min-oran", 2.0);
            int wk = winner == a ? w.atkKills : w.defKills, lk = winner == a ? w.defKills : w.atkKills;
            conquer = wk >= min && wk >= lk * ratio;
        }
        pl.db.update("UPDATE active_wars SET durum=?, bitis_zamani=? WHERE id=?", conquer ? "FETIH" : "BITTI", now, w.id);

        List<Player> ps = new ArrayList<>();
        if (a != null) ps.addAll(pl.towns.online(a));
        if (d != null) ps.addAll(pl.towns.online(d));

        if (winner == null) {
            if (reasonKey.equals("savas.berabere")) {
                pl.towns.broadcast("savas.berabere-duyuru", "saldiran", an, "savunan", dn, "a", as, "d", ds);
                for (Player p : ps) result(p, "berabere", as, ds);
                snd(ps, Sound.BLOCK_BELL_USE, 1f, 0.8f);
                snd(ps, Sound.BLOCK_BELL_RESONATE, 1f, 0.8f);
            } else {
                pl.towns.broadcast(reasonKey, "saldiran", an, "savunan", dn);
            }
            pl.map.markDirty();
            return;
        }

        // kazanan var: istatistik
        addStat("win:" + winner.key);
        if (lose != null) addStat("loss:" + lose.key);
        for (UUID u : winner.members) addStat("pwin:" + u);
        String ln = lose == null ? "?" : lose.name;
        if (destroyed) pl.towns.broadcast("savas.yikildi-duyuru", "kazanan", winner.name, "kaybeden", ln);
        else pl.towns.broadcast("savas.kazanan-duyuru", "kazanan", winner.name, "a", as, "d", ds);
        List<Player> won = pl.towns.online(winner), lost = lose == null ? new ArrayList<>() : pl.towns.online(lose);
        for (Player p : won) result(p, "kazandi", as, ds);
        for (Player p : lost) result(p, "kaybetti", as, ds);
        snd(won, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        snd(won, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        snd(won, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
        snd(won, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
        snd(lost, Sound.ENTITY_WITHER_DEATH, 0.6f, 1f);
        snd(lost, Sound.ENTITY_WITHER_AMBIENT, 1f, 0.7f);
        if (conquer && lose != null) {
            pl.towns.broadcast("savas.fetih", "kazanan", winner.name, "kaybeden", lose.name, "a", as, "d", ds);
            pl.towns.annex(winner, lose);
            return;
        }
        pl.map.markDirty();
    }

    private void result(Player p, String kind, String a, String d) {
        p.showTitle(Title.title(Messages.c(pl.msg.raw("savas." + kind + "-baslik")),
                Messages.c(pl.msg.raw("savas." + kind + "-alt", "a", a, "d", d)),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(5), Duration.ofSeconds(1))));
    }

    /** Bir kasaba silindi/yikildi: rakip kazanir. */
    void endAllOf(String townKey) {
        for (War w : new ArrayList<>(wars.values())) {
            if (!w.attacker.equals(townKey) && !w.defender.equals(townKey)) continue;
            Town other = pl.towns.towns.get(w.attacker.equals(townKey) ? w.defender : w.attacker);
            if (other == null || other.ruined) finish(w, "savas.bitti-silindi", null, false);
            else finish(w, "savas.bitti-silindi", other, true);
        }
    }

    void endAll() {
        for (War w : new ArrayList<>(wars.values())) finish(w, "savas.bitti-yonetici", null, false);
    }

    /** Her saniye: sure, yikilan kasaba kontrolu, ust bar. */
    void tick() {
        long now = System.currentTimeMillis();
        for (War w : new ArrayList<>(wars.values())) {
            Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
            boolean aDead = a == null || a.ruined, dDead = d == null || d.ruined;
            if (aDead && dDead) { finish(w, "savas.bitti-silindi", null, false); continue; }
            if (dDead) { finish(w, "", a, true); continue; }
            if (aDead) { finish(w, "", d, true); continue; }
            if (now >= w.end) {
                if (w.atkKills > w.defKills) finish(w, "", a, false);
                else if (w.defKills > w.atkKills) finish(w, "", d, false);
                else finish(w, "savas.berabere", null, false);
            }
        }
        offers.entrySet().removeIf(en -> {
            if (en.getValue().expires() >= now) return false;
            Town a = pl.towns.towns.get(en.getValue().attacker()), d = pl.towns.towns.get(en.getKey());
            if (a != null) pl.towns.notifyTown(a, "savas.teklif-zaman", "kasaba", d == null ? en.getKey() : d.name);
            return true;
        });
        updateBars();
    }

    /** Kasaba anahtari degisti. */
    void renameTown(String oldKey, String newKey) {
        for (War w : new ArrayList<>(wars.values())) {
            if (!w.attacker.equals(oldKey) && !w.defender.equals(oldKey)) continue;
            String a = w.attacker.equals(oldKey) ? newKey : w.attacker;
            String d = w.defender.equals(oldKey) ? newKey : w.defender;
            War nw = new War(w.id, a, d, w.start, w.end);
            nw.atkKills = w.atkKills; nw.defKills = w.defKills;
            wars.put(w.id, nw);
            Town ta = pl.towns.towns.get(a), td = pl.towns.towns.get(d);
            pl.db.update("UPDATE active_wars SET saldiran_kasaba=?, savunan_kasaba=? WHERE id=?",
                    ta == null ? a : ta.name, td == null ? d : td.name, w.id);
        }
    }
}
