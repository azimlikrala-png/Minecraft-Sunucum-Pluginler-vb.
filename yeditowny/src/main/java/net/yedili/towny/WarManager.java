package net.yedili.towny;

import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import net.yedili.towny.Model.War;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Kasabalar arasi savas: ilan, sure, bitis ve Neon/SQLite "active_wars" tablosu (web sitesi icin). */
final class WarManager {
    private final YediliTowny pl;
    final Map<String, War> wars = new LinkedHashMap<>();
    private final Map<String, Long> lastEnd = new HashMap<>();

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
        long now = System.currentTimeMillis();
        long end = now + pl.getConfig().getLong("savas.sure-dakika", 60) * 60_000L;
        War w = new War(UUID.randomUUID().toString(), t.key, target.key, now, end);
        wars.put(w.id, w);
        pl.db.update("INSERT INTO active_wars(id,saldiran_kasaba,savunan_kasaba,baslangic_zamani,bitis_zamani,durum) VALUES(?,?,?,?,?,?)",
                w.id, t.name, target.name, now, end, "DEVAM_EDIYOR");
        pl.towns.broadcast("savas.ilan", "saldiran", t.name, "savunan", target.name,
                "dakika", String.valueOf(pl.getConfig().getLong("savas.sure-dakika", 60)));
        pl.map.markDirty();
        return true;
    }

    void end(War w, String reasonKey) {
        if (wars.remove(w.id) == null) return;
        long now = System.currentTimeMillis();
        lastEnd.put(w.attacker, now);
        lastEnd.put(w.defender, now);
        pl.db.update("UPDATE active_wars SET durum=?, bitis_zamani=? WHERE id=?", "BITTI", now, w.id);
        Town a = pl.towns.towns.get(w.attacker), d = pl.towns.towns.get(w.defender);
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
    }

    /** Kasaba anahtari degisti. */
    void renameTown(String oldKey, String newKey) {
        for (War w : new ArrayList<>(wars.values())) {
            if (!w.attacker.equals(oldKey) && !w.defender.equals(oldKey)) continue;
            String a = w.attacker.equals(oldKey) ? newKey : w.attacker;
            String d = w.defender.equals(oldKey) ? newKey : w.defender;
            War nw = new War(w.id, a, d, w.start, w.end);
            wars.put(w.id, nw);
            Town ta = pl.towns.towns.get(a), td = pl.towns.towns.get(d);
            pl.db.update("UPDATE active_wars SET saldiran_kasaba=?, savunan_kasaba=? WHERE id=?",
                    ta == null ? a : ta.name, td == null ? d : td.name, w.id);
        }
    }
}
