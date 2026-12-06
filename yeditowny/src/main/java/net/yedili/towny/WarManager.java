package net.yedili.towny;

import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import net.yedili.towny.Model.War;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.ChunkKey;
import org.bukkit.entity.Player;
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
            Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
            if (a != null) pl.towns.notifyTown(a, "savas.skor", "saldiran", a.name, "savunan", d == null ? "?" : d.name,
                    "a", String.valueOf(w.atkKills), "d", String.valueOf(w.defKills));
            if (d != null) pl.towns.notifyTown(d, "savas.skor", "saldiran", a == null ? "?" : a.name, "savunan", d.name,
                    "a", String.valueOf(w.atkKills), "d", String.valueOf(w.defKills));
            return;
        }
    }

    void end(War w, String reasonKey) {
        if (wars.remove(w.id) == null) return;
        long now = System.currentTimeMillis();
        lastEnd.put(w.attacker, now);
        lastEnd.put(w.defender, now);
        Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
        Town win = null, lose = null;
        if (reasonKey.equals("savas.bitti") && a != null && d != null && pl.getConfig().getBoolean("savas.fetih-aktif", true)) {
            int min = pl.getConfig().getInt("savas.fetih-min-olum", 10);
            double ratio = pl.getConfig().getDouble("savas.fetih-min-oran", 2.0);
            if (w.atkKills >= min && w.atkKills >= w.defKills * ratio) { win = a; lose = d; }
            else if (w.defKills >= min && w.defKills >= w.atkKills * ratio) { win = d; lose = a; }
        }
        pl.db.update("UPDATE active_wars SET durum=?, bitis_zamani=? WHERE id=?", win != null ? "FETIH" : "BITTI", now, w.id);
        if (win != null) {
            pl.towns.broadcast("savas.fetih", "kazanan", win.name, "kaybeden", lose.name,
                    "a", String.valueOf(w.atkKills), "d", String.valueOf(w.defKills));
            pl.towns.annex(win, lose);
            return;
        }
        pl.towns.broadcast(reasonKey, "saldiran", a == null ? w.attacker : a.name, "savunan", d == null ? w.defender : d.name);
        pl.map.markDirty();
    }

    void endAllOf(String townKey) {
        for (War w : new ArrayList<>(wars.values())) {
            if (w.attacker.equals(townKey) || w.defender.equals(townKey)) end(w, "savas.bitti-silindi");
        }
    }

    void endAll() {
        for (War w : new ArrayList<>(wars.values())) end(w, "savas.bitti-yonetici");
    }

    void tick() {
        long now = System.currentTimeMillis();
        for (War w : new ArrayList<>(wars.values())) if (now >= w.end) end(w, "savas.bitti");
        offers.entrySet().removeIf(en -> {
            if (en.getValue().expires() >= now) return false;
            Town a = pl.towns.towns.get(en.getValue().attacker()), d = pl.towns.towns.get(en.getKey());
            if (a != null) pl.towns.notifyTown(a, "savas.teklif-zaman", "kasaba", d == null ? en.getKey() : d.name);
            return true;
        });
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
