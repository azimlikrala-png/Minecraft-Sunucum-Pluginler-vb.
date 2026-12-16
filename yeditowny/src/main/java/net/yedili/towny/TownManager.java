package net.yedili.towny;

import net.yedili.towny.Model.ChunkKey;
import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.Nation;
import net.yedili.towny.Model.Rank;
import net.yedili.towny.Model.Resident;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Kasaba, ulus, arazi, banka, vergi ve harabe mantigi + bellek ici veri + veritabani senkronu. */
final class TownManager {
    record Invite(String target, long expires) { }

    static final String SQL_RES = "INSERT INTO residents(rid,name,town,town_rank,nation_rank,job,balance,job_changed,perms) VALUES(?,?,?,?,?,?,?,?,?) "
            + "ON CONFLICT(rid) DO UPDATE SET name=excluded.name, town=excluded.town, town_rank=excluded.town_rank, nation_rank=excluded.nation_rank, job=excluded.job, balance=excluded.balance, job_changed=excluded.job_changed, perms=excluded.perms";
    static final String SQL_TOWN = "INSERT INTO towns(tkey,name,mayor,nation,bank,debt,tax,ruined,alarm,created,home_world,home_x,home_z,perm_sakin,perm_yardimci,spawn_x,spawn_y,spawn_z) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
            + "ON CONFLICT(tkey) DO UPDATE SET name=excluded.name, mayor=excluded.mayor, nation=excluded.nation, bank=excluded.bank, debt=excluded.debt, tax=excluded.tax, ruined=excluded.ruined, alarm=excluded.alarm, created=excluded.created, home_world=excluded.home_world, home_x=excluded.home_x, home_z=excluded.home_z, perm_sakin=excluded.perm_sakin, perm_yardimci=excluded.perm_yardimci, spawn_x=excluded.spawn_x, spawn_y=excluded.spawn_y, spawn_z=excluded.spawn_z";
    static final String SQL_NATION = "INSERT INTO nations(nkey,name,king,capital) VALUES(?,?,?,?) "
            + "ON CONFLICT(nkey) DO UPDATE SET name=excluded.name, king=excluded.king, capital=excluded.capital";
    static final String SQL_CLAIM = "INSERT INTO claims(world,cx,cz,town,owner,price) VALUES(?,?,?,?,?,?) "
            + "ON CONFLICT(world,cx,cz) DO UPDATE SET town=excluded.town, owner=excluded.owner, price=excluded.price";
    static final String SQL_STAT = "INSERT INTO stats(k,v) VALUES(?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v";

    final YediliTowny pl;
    final Map<UUID, Resident> residents = new HashMap<>();
    final Map<String, Town> towns = new LinkedHashMap<>();
    final Map<String, Nation> nations = new LinkedHashMap<>();
    final Map<ChunkKey, Claim> claims = new HashMap<>();
    final Map<String, Long> stats = new HashMap<>();
    final Map<UUID, Invite> townInvites = new HashMap<>();
    final Map<String, Invite> nationInvites = new HashMap<>();
    private final Set<UUID> dirtyRes = new HashSet<>();
    private final Set<String> dirtyTowns = new HashSet<>();
    private final Set<String> dirtyNations = new HashSet<>();

    TownManager(YediliTowny pl) { this.pl = pl; }

    // ------------------------------------------------------------------ yukleme / kaydetme
    void load() {
        Database db = pl.db;
        db.query("SELECT rid,name,town,town_rank,nation_rank,job,balance,job_changed,perms FROM residents", rs -> {
            Resident r = new Resident(UUID.fromString(rs.getString(1)), rs.getString(2));
            r.town = rs.getString(3);
            try { r.rank = Rank.valueOf(rs.getString(4)); } catch (Exception ignored) { r.rank = Rank.SAKIN; }
            r.nationRank = rs.getString(5);
            r.job = rs.getString(6);
            r.balance = rs.getLong(7);
            r.jobChanged = rs.getLong(8);
            r.perms = rs.getObject(9) == null ? -1 : rs.getInt(9);
            residents.put(r.id, r);
        });
        db.query("SELECT tkey,name,mayor,nation,bank,debt,tax,ruined,alarm,created,home_world,home_x,home_z,perm_sakin,perm_yardimci,spawn_x,spawn_y,spawn_z FROM towns", rs -> {
            Town t = new Town(rs.getString(1), rs.getString(2));
            t.mayor = UUID.fromString(rs.getString(3));
            t.nation = rs.getString(4);
            t.bank = rs.getLong(5);
            t.debt = rs.getLong(6);
            t.tax = rs.getLong(7);
            t.ruined = rs.getInt(8) == 1;
            t.alarm = rs.getInt(9) == 1;
            t.created = rs.getLong(10);
            t.homeWorld = rs.getString(11);
            t.homeX = rs.getInt(12);
            t.homeZ = rs.getInt(13);
            t.permSakin = rs.getObject(14) == null ? Model.P_HEPSI : rs.getInt(14);
            t.permYardimci = rs.getObject(15) == null ? Model.P_HEPSI : rs.getInt(15);
            if (rs.getObject(16) != null) { t.spawnX = rs.getInt(16); t.spawnY = rs.getInt(17); t.spawnZ = rs.getInt(18); }
            towns.put(t.key, t);
        });
        db.query("SELECT nkey,name,king,capital FROM nations", rs -> {
            Nation n = new Nation(rs.getString(1), rs.getString(2));
            n.king = UUID.fromString(rs.getString(3));
            n.capital = rs.getString(4);
            nations.put(n.key, n);
        });
        db.query("SELECT world,cx,cz,town,owner,price FROM claims", rs -> {
            Claim c = new Claim(new ChunkKey(rs.getString(1), rs.getInt(2), rs.getInt(3)), rs.getString(4));
            String o = rs.getString(5);
            c.owner = o == null ? null : UUID.fromString(o);
            c.price = rs.getLong(6);
            claims.put(c.key, c);
        });
        db.query("SELECT k,v FROM stats", rs -> stats.put(rs.getString(1), rs.getLong(2)));
        // baglantilari kur
        for (Resident r : residents.values()) {
            if (r.town == null) continue;
            Town t = towns.get(r.town);
            if (t == null) { r.town = null; r.rank = Rank.SAKIN; r.nationRank = null; }
            else t.members.add(r.id);
        }
        for (Town t : towns.values()) {
            t.members.add(t.mayor);
            if (t.nation != null) {
                Nation n = nations.get(t.nation);
                if (n == null) t.nation = null; else n.towns.add(t.key);
            }
        }
        for (Resident r : residents.values()) {
            if (!"VEZIR".equals(r.nationRank)) continue;
            Town t = townOf(r);
            if (t != null && t.nation != null && nations.containsKey(t.nation)) nations.get(t.nation).viziers.add(r.id);
            else r.nationRank = null;
        }
        claims.values().removeIf(c -> !towns.containsKey(c.town));
        pl.getLogger().info(towns.size() + " kasaba, " + nations.size() + " ulus, " + claims.size() + " chunk, " + residents.size() + " oyuncu yuklendi.");
    }

    void dirty(Resident r) { dirtyRes.add(r.id); }
    void dirty(Town t) { dirtyTowns.add(t.key); }
    void dirty(Nation n) { dirtyNations.add(n.key); }

    void flush() {
        Database db = pl.db;
        for (UUID id : dirtyRes) {
            Resident r = residents.get(id);
            if (r != null) db.update(SQL_RES, r.id.toString(), r.name, r.town, r.rank.name(), r.nationRank, r.job, r.balance, r.jobChanged, r.perms);
        }
        dirtyRes.clear();
        for (String k : dirtyTowns) {
            Town t = towns.get(k);
            if (t != null) db.update(SQL_TOWN, t.key, t.name, t.mayor.toString(), t.nation, t.bank, t.debt, t.tax, t.ruined, t.alarm, t.created, t.homeWorld, t.homeX, t.homeZ, t.permSakin, t.permYardimci, t.spawnX, t.spawnY, t.spawnZ);
        }
        dirtyTowns.clear();
        for (String k : dirtyNations) {
            Nation n = nations.get(k);
            if (n != null) db.update(SQL_NATION, n.key, n.name, n.king.toString(), n.capital);
        }
        dirtyNations.clear();
    }

    void saveClaim(Claim c) {
        pl.db.update(SQL_CLAIM, c.key.world(), c.key.x(), c.key.z(), c.town, c.owner == null ? null : c.owner.toString(), c.price);
    }

    void deleteClaim(ChunkKey k) {
        claims.remove(k);
        pl.db.update("DELETE FROM claims WHERE world=? AND cx=? AND cz=?", k.world(), k.x(), k.z());
    }

    long stat(String k, long def) { return stats.getOrDefault(k, def); }

    void setStat(String k, long v) {
        stats.put(k, v);
        pl.db.update(SQL_STAT, k, v);
    }

    // ------------------------------------------------------------------ erisim yardimcilari
    Resident res(Player p) {
        Resident r = residents.get(p.getUniqueId());
        if (r == null) {
            r = new Resident(p.getUniqueId(), p.getName());
            r.balance = pl.getConfig().getLong("ekonomi.baslangic-bakiye", 1000);
            residents.put(r.id, r);
            dirty(r);
        } else if (!r.name.equals(p.getName())) {
            r.name = p.getName();
            dirty(r);
        }
        return r;
    }

    Resident byName(String name) {
        for (Resident r : residents.values()) if (r.name.equalsIgnoreCase(name)) return r;
        return null;
    }

    Town townOf(Resident r) { return r == null || r.town == null ? null : towns.get(r.town); }

    Town townOf(Player p) { return townOf(res(p)); }

    Town find(String name) { return towns.get(Model.key(name)); }

    Nation nationOf(Town t) { return t == null || t.nation == null ? null : nations.get(t.nation); }

    boolean isMayor(Town t, UUID id) { return t.mayor.equals(id); }

    /** Uye bu kasabada verilen islemi (blok kir/koy, sandik, kullanim, varlik) yapabilir mi? Baskan her zaman yapar. */
    boolean hasPerm(Town t, Resident r, int bit) {
        if (t.mayor.equals(r.id)) return true;
        int mask = r.perms >= 0 ? r.perms : (r.rank == Rank.YARDIMCI ? t.permYardimci : t.permSakin);
        return (mask & bit) != 0;
    }

    boolean isStaff(Resident r) { return r.rank == Rank.BASKAN || r.rank == Rank.YARDIMCI; }

    static ChunkKey ck(Location l) { return new ChunkKey(l.getWorld().getName(), l.getBlockX() >> 4, l.getBlockZ() >> 4); }

    Claim claimAt(Location l) { return claims.get(ck(l)); }

    Town townAt(Location l) {
        Claim c = claimAt(l);
        return c == null ? null : towns.get(c.town);
    }

    int countClaims(String tkey) {
        int n = 0;
        for (Claim c : claims.values()) if (c.town.equals(tkey)) n++;
        return n;
    }

    List<Player> online(Town t) {
        List<Player> out = new ArrayList<>();
        for (UUID id : t.members) { Player p = Bukkit.getPlayer(id); if (p != null) out.add(p); }
        return out;
    }

    void notifyTown(Town t, String key, String... kv) {
        for (Player p : online(t)) pl.msg.send(p, key, kv);
    }

    void broadcast(String key, String... kv) {
        Bukkit.getServer().broadcast(Messages.c(pl.msg.prefix + pl.msg.raw(key, kv)));
    }

    String status(Town t) {
        if (t.ruined) return pl.msg.raw("durum.yagma");
        if (pl.wars.warOf(t.key) != null) return pl.msg.raw("durum.savas");
        return pl.msg.raw("durum.korumali");
    }

    String money(long n) { return pl.eco.fmt(n); }

    String homeCoords(Town t) { return t.homeWorld + " " + (t.homeX * 16 + 8) + ", " + (t.homeZ * 16 + 8); }

    // ------------------------------------------------------------------ arazi kurallari
    boolean isOcean(World w, int cx, int cz) {
        int y = w.getSeaLevel();
        int[][] pts = {{2, 2}, {13, 2}, {2, 13}, {13, 13}, {8, 8}};
        for (int[] p : pts) {
            String b = String.valueOf(w.getBiome(cx * 16 + p[0], y, cz * 16 + p[1])).toLowerCase();
            if (!b.contains("ocean")) return false;
        }
        return true;
    }

    /** Chunk alinabilir mi? Degilse messages.yml anahtarini dondurur. */
    String claimBlock(World w, int cx, int cz) {
        if (pl.getConfig().getStringList("arazi.yasakli-dunyalar").contains(w.getName())) return "arazi.yasakli-dunya";
        java.util.List<String> ok = pl.getConfig().getStringList("arazi.izinli-dunyalar");
        if (!ok.isEmpty() && ok.stream().noneMatch(n -> n.equalsIgnoreCase(w.getName()))) return "arazi.yasakli-dunya";
        if (claims.containsKey(new ChunkKey(w.getName(), cx, cz))) return "arazi.dolu";
        if (!pl.getConfig().getBoolean("arazi.okyanus-claim", false) && isOcean(w, cx, cz)) return "arazi.okyanus";
        return null;
    }

    private boolean adjacent(Town t, String world, int cx, int cz) {
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] o : d) {
            Claim c = claims.get(new ChunkKey(world, cx + o[0], cz + o[1]));
            if (c != null && c.town.equals(t.key)) return true;
        }
        return false;
    }

    int claimLimit(Town t) {
        if (!pl.getConfig().getBoolean("arazi.limit-aktif", false)) return Integer.MAX_VALUE;
        return pl.getConfig().getInt("arazi.baz-claim", 10) + pl.getConfig().getInt("arazi.uye-basina-claim", 5) * t.members.size();
    }

    String limitText(Town t) {
        int l = claimLimit(t);
        return l == Integer.MAX_VALUE ? pl.msg.raw("arazi.sinirsiz") : String.valueOf(l);
    }

    /** Siradaki chunk'in fiyati: her buyumede artar. */
    long claimCost(Town t) {
        double base = pl.getConfig().getDouble("arazi.claim-maliyeti", 100);
        double artis = pl.getConfig().getDouble("arazi.maliyet-artis", 0.05);
        double v = base * (1.0 + countClaims(t.key) * artis);
        double cap = pl.getConfig().getDouble("arazi.maliyet-tavan", 0);
        if (cap > 0) v = Math.min(v, cap);
        return Math.max(1, Math.round(v));
    }

    // ------------------------------------------------------------------ seviyeler (Koy, Ilce, Sehir, Il, Ulke, Kita)
    record Level(String name, int chunks) { }

    List<Level> levels() {
        List<Level> out = new ArrayList<>();
        var sec = pl.getConfig().getConfigurationSection("seviyeler");
        if (sec != null) for (String id : sec.getKeys(false)) {
            out.add(new Level(sec.getString(id + ".ad", id), sec.getInt(id + ".chunk", 1)));
        }
        out.sort(java.util.Comparator.comparingInt(Level::chunks));
        if (out.isEmpty()) out.add(new Level("Köy", 1));
        return out;
    }

    Level levelFor(int chunks) {
        Level cur = null;
        for (Level l : levels()) if (chunks >= l.chunks()) cur = l;
        return cur == null ? levels().get(0) : cur;
    }

    Level nextLevel(int chunks) {
        for (Level l : levels()) if (l.chunks() > chunks) return l;
        return null;
    }

    String levelName(Town t) { return levelFor(countClaims(t.key)).name(); }

    /** Baska bir kasabanin arazisine en yakin chunk uzakligi (Chebyshev). Yoksa Integer.MAX_VALUE. */
    int nearestForeign(String ownTown, String world, int cx, int cz) {
        int best = Integer.MAX_VALUE;
        for (Claim c : claims.values()) {
            if (c.town.equals(ownTown) || !c.key.world().equals(world)) continue;
            int d = Math.max(Math.abs(c.key.x() - cx), Math.abs(c.key.z() - cz));
            if (d < best) best = d;
        }
        return best;
    }

    /** Savasi kazanan kasaba, kaybedeni fetheder: arazi, banka ve uyeler kazanana gecer. */
    void annex(Town win, Town lose) {
        boolean takeMembers = pl.getConfig().getBoolean("savas.fetih-uyeleri-al", true);
        for (Claim c : new ArrayList<>(claims.values())) {
            if (!c.town.equals(lose.key)) continue;
            c.town = win.key;
            saveClaim(c);
        }
        for (UUID id : new ArrayList<>(lose.members)) {
            Resident m = residents.get(id);
            if (m == null) continue;
            m.rank = Rank.SAKIN;
            m.nationRank = null;
            if (takeMembers) { m.town = win.key; win.members.add(id); } else m.town = null;
            m.perms = -1;
            dirty(m);
        }
        win.bank += lose.bank;
        dirty(win);
        Nation n = nationOf(lose);
        if (n != null) {
            if (lose.key.equals(n.capital)) dissolveNation(n);
            else { n.towns.remove(lose.key); dirty(n); }
        }
        pl.wars.endAllOf(lose.key);
        towns.remove(lose.key);
        pl.db.update("DELETE FROM towns WHERE tkey=?", lose.key);
        dirtyTowns.remove(lose.key);
        pl.map.markDirty();
    }

    // ------------------------------------------------------------------ kasaba islemleri
    boolean createTown(Player p, String name) {
        Resident r = res(p);
        if (r.town != null) { pl.msg.send(p, "kasaba.zaten-kasabada"); return false; }
        int maxKur = pl.getConfig().getInt("kasaba.max-kurma", 1);
        if (maxKur > 0 && !p.hasPermission("yeditilowny.bypass")) {
            long owned = 0;
            for (Town ot : towns.values()) if (ot.mayor.equals(p.getUniqueId())) owned++;
            if (Math.max(owned, stat("founded:" + p.getUniqueId(), 0)) >= maxKur) {
                pl.msg.send(p, "kasaba.kurma-limiti", "limit", String.valueOf(maxKur));
                return false;
            }
        }
        int min = pl.getConfig().getInt("kasaba.min-isim", 3), max = pl.getConfig().getInt("kasaba.max-isim", 20);
        if (!name.matches("[\\p{L}0-9_]{" + min + "," + max + "}")) {
            pl.msg.send(p, "kasaba.gecersiz-isim", "min", String.valueOf(min), "max", String.valueOf(max));
            return false;
        }
        String k = Model.key(name);
        if (towns.containsKey(k)) { pl.msg.send(p, "kasaba.isim-alinmis"); return false; }
        long cost = pl.getConfig().getLong("kasaba.kurma-maliyeti", 500);
        if (r.balance < cost) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", money(cost)); return false; }
        Location l = p.getLocation();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        String why = claimBlock(l.getWorld(), cx, cz);
        if (why != null) { pl.msg.send(p, why); return false; }
        int minBlocks = pl.getConfig().getInt("kasaba.kasabalar-arasi-mesafe-blok", 300);
        int near = nearestForeign(null, l.getWorld().getName(), cx, cz);
        if (near != Integer.MAX_VALUE && near * 16 < minBlocks) {
            pl.msg.send(p, "arazi.cok-yakin", "mesafe", String.valueOf(minBlocks));
            return false;
        }
        r.balance -= cost;
        Town t = new Town(k, name);
        t.mayor = p.getUniqueId();
        t.created = System.currentTimeMillis();
        t.homeWorld = l.getWorld().getName();
        t.homeX = cx;
        t.homeZ = cz;
        t.members.add(r.id);
        towns.put(k, t);
        setStat("founded:" + p.getUniqueId(), stat("founded:" + p.getUniqueId(), 0) + 1);
        r.town = k;
        r.rank = Rank.BASKAN;
        Claim c = new Claim(new ChunkKey(t.homeWorld, cx, cz), k);
        claims.put(c.key, c);
        saveClaim(c);
        dirty(t);
        dirty(r);
        broadcast("kasaba.kuruldu", "kasaba", name, "oyuncu", p.getName());
        pl.map.markDirty();
        return true;
    }

    void deleteTown(Town t) {
        for (UUID id : new ArrayList<>(t.members)) {
            Resident m = residents.get(id);
            if (m != null) { m.town = null; m.rank = Rank.SAKIN; m.nationRank = null; dirty(m); }
        }
        List<ChunkKey> mine = new ArrayList<>();
        for (Claim c : claims.values()) if (c.town.equals(t.key)) mine.add(c.key);
        for (ChunkKey k : mine) claims.remove(k);
        pl.db.update("DELETE FROM claims WHERE town=?", t.key);
        Nation n = nationOf(t);
        if (n != null) {
            if (t.key.equals(n.capital)) dissolveNation(n);
            else { n.towns.remove(t.key); dirty(n); }
        }
        pl.wars.endAllOf(t.key);
        towns.remove(t.key);
        pl.db.update("DELETE FROM towns WHERE tkey=?", t.key);
        dirtyTowns.remove(t.key);
        pl.map.markDirty();
    }

    boolean rename(Player p, String name) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        int min = pl.getConfig().getInt("kasaba.min-isim", 3), max = pl.getConfig().getInt("kasaba.max-isim", 20);
        if (!name.matches("[\\p{L}0-9_]{" + min + "," + max + "}")) {
            pl.msg.send(p, "kasaba.gecersiz-isim", "min", String.valueOf(min), "max", String.valueOf(max));
            return false;
        }
        String nk = Model.key(name);
        if (!nk.equals(t.key) && towns.containsKey(nk)) { pl.msg.send(p, "kasaba.isim-alinmis"); return false; }
        if (nk.equals(t.key)) { t.name = name; dirty(t); pl.map.markDirty(); pl.msg.send(p, "kasaba.isim-degisti", "kasaba", name); return true; }
        // anahtar degisir: kasabayi yeniden kaydet
        String old = t.key;
        Town nt = new Town(nk, name);
        nt.mayor = t.mayor; nt.nation = t.nation; nt.bank = t.bank; nt.debt = t.debt; nt.tax = t.tax; nt.ruined = t.ruined;
        nt.permSakin = t.permSakin; nt.permYardimci = t.permYardimci; nt.spawnX = t.spawnX; nt.spawnY = t.spawnY; nt.spawnZ = t.spawnZ;
        nt.alarm = t.alarm; nt.created = t.created; nt.homeWorld = t.homeWorld; nt.homeX = t.homeX; nt.homeZ = t.homeZ;
        nt.members.addAll(t.members);
        towns.remove(old);
        towns.put(nk, nt);
        for (UUID id : nt.members) { Resident m = residents.get(id); if (m != null) { m.town = nk; dirty(m); } }
        for (Claim c : claims.values()) if (c.town.equals(old)) { c.town = nk; saveClaim(c); }
        Nation n = nationOf(nt);
        if (n != null) {
            n.towns.remove(old); n.towns.add(nk);
            if (old.equals(n.capital)) n.capital = nk;
            dirty(n);
        }
        pl.wars.renameTown(old, nk);
        pl.db.update("DELETE FROM towns WHERE tkey=?", old);
        dirtyTowns.remove(old);
        dirty(nt);
        pl.map.markDirty();
        pl.msg.send(p, "kasaba.isim-degisti", "kasaba", name);
        return true;
    }

    boolean invite(Player p, String targetName) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Player tp = Bukkit.getPlayerExact(targetName);
        if (tp == null) { pl.msg.send(p, "oyuncu.cevrimdisi", "oyuncu", targetName); return false; }
        Resident tr = res(tp);
        if (tr.town != null) { pl.msg.send(p, "kasaba.hedef-kasabada"); return false; }
        long ttl = pl.getConfig().getLong("kasaba.davet-suresi-saniye", 120) * 1000L;
        townInvites.put(tp.getUniqueId(), new Invite(t.key, System.currentTimeMillis() + ttl));
        pl.msg.send(p, "kasaba.davet-gonderildi", "oyuncu", tp.getName());
        pl.msg.send(tp, "kasaba.davet-geldi", "kasaba", t.name);
        return true;
    }

    boolean join(Player p, String townName) {
        Resident r = res(p);
        if (r.town != null) { pl.msg.send(p, "kasaba.zaten-kasabada"); return false; }
        Town t = find(townName);
        Invite inv = townInvites.get(p.getUniqueId());
        if (t == null || inv == null || !inv.target().equals(t.key) || inv.expires() < System.currentTimeMillis()) {
            pl.msg.send(p, "kasaba.davet-yok");
            return false;
        }
        townInvites.remove(p.getUniqueId());
        r.town = t.key;
        r.rank = Rank.SAKIN;
        t.members.add(r.id);
        dirty(r);
        dirty(t);
        notifyTown(t, "kasaba.uye-katildi", "oyuncu", p.getName());
        return true;
    }

    private void removeMember(Town t, Resident r) {
        t.members.remove(r.id);
        r.town = null;
        r.rank = Rank.SAKIN;
        Nation n = nationOf(t);
        if (n != null) n.viziers.remove(r.id);
        r.nationRank = null;
        for (Claim c : claims.values()) {
            if (c.town.equals(t.key) && r.id.equals(c.owner)) { c.owner = null; c.price = 0; saveClaim(c); }
        }
        dirty(r);
        dirty(t);
    }

    boolean leave(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (isMayor(t, r.id)) { pl.msg.send(p, "kasaba.baskan-ayrilamaz"); return false; }
        removeMember(t, r);
        pl.msg.send(p, "kasaba.ayrildin", "kasaba", t.name);
        notifyTown(t, "kasaba.uye-ayrildi", "oyuncu", p.getName());
        return true;
    }

    boolean kick(Player p, String targetName) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Resident tr = byName(targetName);
        if (tr == null || !t.members.contains(tr.id)) { pl.msg.send(p, "kasaba.uye-degil", "oyuncu", targetName); return false; }
        if (isMayor(t, tr.id) || (tr.rank == Rank.YARDIMCI && !isMayor(t, r.id))) { pl.msg.send(p, "kasaba.atilamaz"); return false; }
        removeMember(t, tr);
        Player tp = Bukkit.getPlayer(tr.id);
        if (tp != null) pl.msg.send(tp, "kasaba.atildin", "kasaba", t.name);
        notifyTown(t, "kasaba.uye-atildi", "oyuncu", tr.name);
        return true;
    }

    boolean setRank(Player p, String targetName, Rank rank) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        Resident tr = byName(targetName);
        if (tr == null || !t.members.contains(tr.id)) { pl.msg.send(p, "kasaba.uye-degil", "oyuncu", targetName); return false; }
        if (tr.id.equals(r.id)) { pl.msg.send(p, "kasaba.kendine-rutbe"); return false; }
        if (rank == Rank.BASKAN) {
            t.mayor = tr.id;
            tr.rank = Rank.BASKAN;
            r.rank = Rank.YARDIMCI;
            Nation n = nationOf(t);
            if (n != null && t.key.equals(n.capital)) { n.king = tr.id; n.viziers.remove(tr.id); tr.nationRank = null; dirty(n); }
            dirty(r);
            dirty(t);
        } else {
            tr.rank = rank;
        }
        dirty(tr);
        notifyTown(t, "kasaba.rutbe-degisti", "oyuncu", tr.name, "rutbe", pl.msg.rank(rank));
        return true;
    }

    // ------------------------------------------------------------------ banka / vergi
    void settleDebt(Town t) {
        if (t.debt > 0) {
            long pay = Math.min(t.bank, t.debt);
            t.bank -= pay;
            t.debt -= pay;
        }
        if (t.debt <= 0 && t.ruined) {
            t.debt = 0;
            t.ruined = false;
            broadcast("harabe.bitti", "kasaba", t.name);
            pl.map.markDirty();
        }
        dirty(t);
    }

    boolean deposit(Player p, long amount) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (amount <= 0) { pl.msg.send(p, "ekonomi.gecersiz-miktar"); return false; }
        if (r.balance < amount) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", money(amount)); return false; }
        r.balance -= amount;
        t.bank += amount;
        boolean hadDebt = t.debt > 0;
        settleDebt(t);
        dirty(r);
        pl.msg.send(p, "banka.yatirildi", "miktar", money(amount), "banka", money(t.bank));
        if (hadDebt) {
            if (t.debt > 0) pl.msg.send(p, "banka.borc-kaldi", "borc", money(t.debt));
            else pl.msg.send(p, "banka.borc-odendi");
        }
        return true;
    }

    boolean withdraw(Player p, long amount) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        if (amount <= 0) { pl.msg.send(p, "ekonomi.gecersiz-miktar"); return false; }
        if (t.ruined || t.debt > 0) { pl.msg.send(p, "banka.borc-var"); return false; }
        if (t.bank < amount) { pl.msg.send(p, "banka.yetersiz", "miktar", money(amount)); return false; }
        t.bank -= amount;
        r.balance += amount;
        dirty(t);
        dirty(r);
        pl.msg.send(p, "banka.cekildi", "miktar", money(amount), "banka", money(t.bank));
        return true;
    }

    boolean setTax(Player p, long amount) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        long max = pl.getConfig().getLong("vergi.uye-vergisi-maks", 1000);
        if (amount < 0 || amount > max) { pl.msg.send(p, "vergi.sinir", "max", money(max)); return false; }
        t.tax = amount;
        dirty(t);
        pl.msg.send(p, "vergi.ayarlandi", "miktar", money(amount));
        notifyTown(t, "vergi.duyuru", "miktar", money(amount));
        return true;
    }

    // ------------------------------------------------------------------ arazi
    boolean claim(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        if (t.ruined) { pl.msg.send(p, "harabe.islem-yok"); return false; }
        Location l = p.getLocation();
        int cx = l.getBlockX() >> 4, cz = l.getBlockZ() >> 4;
        String why = claimBlock(l.getWorld(), cx, cz);
        if (why != null) { pl.msg.send(p, why); return false; }
        int have = countClaims(t.key);
        if (have >= claimLimit(t)) { pl.msg.send(p, "arazi.limit", "limit", String.valueOf(claimLimit(t))); return false; }
        int buf = pl.getConfig().getInt("arazi.yabanci-mesafe-chunk", 2);
        if (nearestForeign(t.key, l.getWorld().getName(), cx, cz) <= buf) { pl.msg.send(p, "arazi.yabanci-yakin"); return false; }
        if (pl.getConfig().getBoolean("arazi.bitisik-zorunlu", true) && have > 0 && !adjacent(t, l.getWorld().getName(), cx, cz)) {
            pl.msg.send(p, "arazi.bitisik-degil");
            return false;
        }
        long cost = claimCost(t);
        if (t.bank < cost) { pl.msg.send(p, "banka.yetersiz", "miktar", money(cost)); return false; }
        String lvBefore = levelName(t);
        t.bank -= cost;
        Claim c = new Claim(new ChunkKey(l.getWorld().getName(), cx, cz), t.key);
        claims.put(c.key, c);
        saveClaim(c);
        dirty(t);
        pl.msg.send(p, "arazi.alindi", "x", String.valueOf(cx), "z", String.valueOf(cz), "maliyet", money(cost));
        String lvAfter = levelName(t);
        if (!lvAfter.equals(lvBefore)) broadcast("seviye.yukseldi", "kasaba", t.name, "seviye", lvAfter);
        pl.map.markDirty();
        return true;
    }

    boolean setSpawn(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Location l = p.getLocation();
        Claim c = claimAt(l);
        if (c == null || !c.town.equals(t.key)) { pl.msg.send(p, "arazi.senin-degil"); return false; }
        t.spawnX = l.getBlockX(); t.spawnY = l.getBlockY(); t.spawnZ = l.getBlockZ();
        t.homeWorld = l.getWorld().getName();
        dirty(t);
        pl.msg.send(p, "spawn.ayarlandi", "x", String.valueOf(t.spawnX), "y", String.valueOf(t.spawnY), "z", String.valueOf(t.spawnZ));
        return true;
    }

    /** Kasaba spawn noktasi (ayarlanmadiysa merkez chunk'in en yuksek blogu). */
    Location spawnOf(Town t) {
        World w = Bukkit.getWorld(t.homeWorld);
        if (w == null) return null;
        if (t.spawnX != null) return new Location(w, t.spawnX + 0.5, t.spawnY, t.spawnZ + 0.5);
        int x = t.homeX * 16 + 8, z = t.homeZ * 16 + 8;
        return new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1.0, z + 0.5);
    }

    boolean unclaim(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Claim c = claimAt(p.getLocation());
        if (c == null || !c.town.equals(t.key)) { pl.msg.send(p, "arazi.senin-degil"); return false; }
        if (c.key.world().equals(t.homeWorld) && c.key.x() == t.homeX && c.key.z() == t.homeZ) { pl.msg.send(p, "arazi.merkez-birakilamaz"); return false; }
        deleteClaim(c.key);
        pl.msg.send(p, "arazi.birakildi", "x", String.valueOf(c.key.x()), "z", String.valueOf(c.key.z()));
        pl.map.markDirty();
        return true;
    }

    boolean plotSell(Player p, long price) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Claim c = claimAt(p.getLocation());
        if (c == null || !c.town.equals(t.key)) { pl.msg.send(p, "arazi.senin-degil"); return false; }
        if (price <= 0) { pl.msg.send(p, "ekonomi.gecersiz-miktar"); return false; }
        c.price = price;
        saveClaim(c);
        pl.msg.send(p, "arsa.satisa-cikti", "fiyat", money(price));
        return true;
    }

    boolean plotUnsell(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        Claim c = claimAt(p.getLocation());
        if (c == null || !c.town.equals(t.key)) { pl.msg.send(p, "arazi.senin-degil"); return false; }
        c.price = 0;
        c.owner = null;
        saveClaim(c);
        pl.msg.send(p, "arsa.iptal");
        return true;
    }

    boolean plotBuy(Player p) {
        Resident r = res(p);
        Claim c = claimAt(p.getLocation());
        if (c == null || c.price <= 0) { pl.msg.send(p, "arsa.satilik-degil"); return false; }
        Town t = towns.get(c.town);
        if (t == null || r.town == null || !r.town.equals(t.key)) { pl.msg.send(p, "arsa.sadece-uye"); return false; }
        if (r.balance < c.price) { pl.msg.send(p, "ekonomi.yetersiz", "miktar", money(c.price)); return false; }
        r.balance -= c.price;
        t.bank += c.price;
        long paid = c.price;
        c.owner = r.id;
        c.price = 0;
        saveClaim(c);
        settleDebt(t);
        dirty(r);
        pl.msg.send(p, "arsa.satin-alindi", "fiyat", money(paid));
        notifyTown(t, "arsa.satildi", "oyuncu", p.getName(), "fiyat", money(paid));
        return true;
    }

    boolean toggleAlarm(Player p, Boolean on) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isStaff(r)) { pl.msg.send(p, "kasaba.yetki-yok"); return false; }
        t.alarm = on == null ? !t.alarm : on;
        dirty(t);
        pl.msg.send(p, t.alarm ? "sinir.alarm-acik" : "sinir.alarm-kapali");
        return true;
    }

    // ------------------------------------------------------------------ ulus
    boolean createNation(Player p, String name) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        if (t.nation != null) { pl.msg.send(p, "ulus.zaten-ulusta"); return false; }
        int min = pl.getConfig().getInt("kasaba.min-isim", 3), max = pl.getConfig().getInt("kasaba.max-isim", 20);
        if (!name.matches("[\\p{L}0-9_]{" + min + "," + max + "}")) {
            pl.msg.send(p, "kasaba.gecersiz-isim", "min", String.valueOf(min), "max", String.valueOf(max));
            return false;
        }
        String k = Model.key(name);
        if (nations.containsKey(k)) { pl.msg.send(p, "ulus.isim-alinmis"); return false; }
        long cost = pl.getConfig().getLong("kasaba.ulus-kurma-maliyeti", 2000);
        if (t.bank < cost) { pl.msg.send(p, "banka.yetersiz", "miktar", money(cost)); return false; }
        t.bank -= cost;
        Nation n = new Nation(k, name);
        n.king = r.id;
        n.capital = t.key;
        n.towns.add(t.key);
        nations.put(k, n);
        t.nation = k;
        dirty(t);
        dirty(n);
        broadcast("ulus.kuruldu", "ulus", name, "kasaba", t.name);
        pl.map.markDirty();
        return true;
    }

    private boolean nationStaff(Nation n, UUID id) { return n.king.equals(id) || n.viziers.contains(id); }

    boolean nationInvite(Player p, String townName) {
        Resident r = res(p);
        Town t = townOf(r);
        Nation n = nationOf(t);
        if (n == null) { pl.msg.send(p, "ulus.ulusta-degil"); return false; }
        if (!nationStaff(n, r.id)) { pl.msg.send(p, "ulus.yetki-yok"); return false; }
        Town target = find(townName);
        if (target == null) { pl.msg.send(p, "kasaba.bulunamadi", "kasaba", townName); return false; }
        if (target.nation != null) { pl.msg.send(p, "ulus.hedef-ulusta"); return false; }
        long ttl = pl.getConfig().getLong("kasaba.davet-suresi-saniye", 120) * 1000L;
        nationInvites.put(target.key, new Invite(n.key, System.currentTimeMillis() + ttl));
        pl.msg.send(p, "ulus.davet-gonderildi", "kasaba", target.name);
        notifyTown(target, "ulus.davet-geldi", "ulus", n.name);
        return true;
    }

    boolean nationJoin(Player p, String nationName) {
        Resident r = res(p);
        Town t = townOf(r);
        if (t == null) { pl.msg.send(p, "kasaba.kasabada-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        if (t.nation != null) { pl.msg.send(p, "ulus.zaten-ulusta"); return false; }
        Nation n = nations.get(Model.key(nationName));
        Invite inv = nationInvites.get(t.key);
        if (n == null || inv == null || !inv.target().equals(n.key) || inv.expires() < System.currentTimeMillis()) {
            pl.msg.send(p, "ulus.davet-yok");
            return false;
        }
        nationInvites.remove(t.key);
        t.nation = n.key;
        n.towns.add(t.key);
        dirty(t);
        dirty(n);
        for (String tk : n.towns) { Town x = towns.get(tk); if (x != null) notifyTown(x, "ulus.kasaba-katildi", "kasaba", t.name); }
        pl.map.markDirty();
        return true;
    }

    private void detach(Town t, Nation n) {
        n.towns.remove(t.key);
        t.nation = null;
        for (UUID id : t.members) { n.viziers.remove(id); Resident m = residents.get(id); if (m != null && m.nationRank != null) { m.nationRank = null; dirty(m); } }
        dirty(t);
        dirty(n);
    }

    boolean nationLeave(Player p) {
        Resident r = res(p);
        Town t = townOf(r);
        Nation n = nationOf(t);
        if (n == null) { pl.msg.send(p, "ulus.ulusta-degil"); return false; }
        if (!isMayor(t, r.id)) { pl.msg.send(p, "kasaba.sadece-baskan"); return false; }
        if (t.key.equals(n.capital)) { pl.msg.send(p, "ulus.baskent-ayrilamaz"); return false; }
        detach(t, n);
        for (String tk : n.towns) { Town x = towns.get(tk); if (x != null) notifyTown(x, "ulus.kasaba-ayrildi", "kasaba", t.name); }
        pl.msg.send(p, "ulus.ayrildin", "ulus", n.name);
        pl.map.markDirty();
        return true;
    }

    boolean nationKick(Player p, String townName) {
        Resident r = res(p);
        Nation n = nationOf(townOf(r));
        if (n == null) { pl.msg.send(p, "ulus.ulusta-degil"); return false; }
        if (!n.king.equals(r.id)) { pl.msg.send(p, "ulus.sadece-kral"); return false; }
        Town target = find(townName);
        if (target == null || !n.towns.contains(target.key)) { pl.msg.send(p, "kasaba.bulunamadi", "kasaba", townName); return false; }
        if (target.key.equals(n.capital)) { pl.msg.send(p, "ulus.baskent-atilamaz"); return false; }
        detach(target, n);
        notifyTown(target, "ulus.atildin", "ulus", n.name);
        pl.msg.send(p, "ulus.kasaba-atildi", "kasaba", target.name);
        pl.map.markDirty();
        return true;
    }

    boolean setVizier(Player p, String targetName, boolean add) {
        Resident r = res(p);
        Nation n = nationOf(townOf(r));
        if (n == null) { pl.msg.send(p, "ulus.ulusta-degil"); return false; }
        if (!n.king.equals(r.id)) { pl.msg.send(p, "ulus.sadece-kral"); return false; }
        Resident tr = byName(targetName);
        Town tt = townOf(tr);
        if (tr == null || tt == null || !n.towns.contains(tt.key)) { pl.msg.send(p, "ulus.uye-degil", "oyuncu", targetName); return false; }
        if (tr.id.equals(n.king)) { pl.msg.send(p, "kasaba.kendine-rutbe"); return false; }
        if (add) { n.viziers.add(tr.id); tr.nationRank = "VEZIR"; } else { n.viziers.remove(tr.id); tr.nationRank = null; }
        dirty(tr);
        pl.msg.send(p, add ? "ulus.vezir-yapildi" : "ulus.vezir-alindi", "oyuncu", tr.name);
        return true;
    }

    boolean deleteNation(Player p) {
        Resident r = res(p);
        Nation n = nationOf(townOf(r));
        if (n == null) { pl.msg.send(p, "ulus.ulusta-degil"); return false; }
        if (!n.king.equals(r.id)) { pl.msg.send(p, "ulus.sadece-kral"); return false; }
        String name = n.name;
        dissolveNation(n);
        broadcast("ulus.silindi", "ulus", name);
        return true;
    }

    void dissolveNation(Nation n) {
        for (String tk : new ArrayList<>(n.towns)) {
            Town t = towns.get(tk);
            if (t == null) continue;
            t.nation = null;
            for (UUID id : t.members) { Resident m = residents.get(id); if (m != null && m.nationRank != null) { m.nationRank = null; dirty(m); } }
            dirty(t);
        }
        nations.remove(n.key);
        dirtyNations.remove(n.key);
        pl.db.update("DELETE FROM nations WHERE nkey=?", n.key);
        pl.map.markDirty();
    }

    String rankLabel(Town t, Resident r) {
        Nation n = nationOf(t);
        if (n != null && n.king.equals(r.id)) return pl.msg.raw("rutbe.kral");
        if (n != null && n.viziers.contains(r.id)) return pl.msg.raw("rutbe.vezir");
        return pl.msg.rank(r.rank);
    }

    // ------------------------------------------------------------------ gunluk vergi / harabe
    void dailyCheck() {
        long now = System.currentTimeMillis();
        long last = stat("last_daily", 0);
        if (last == 0) { setStat("last_daily", now); return; }
        if (now - last < 24L * 3600_000L) return;
        setStat("last_daily", now);
        runDaily();
        pl.eco.resetDaily();
    }

    void runDaily() {
        long perChunk = pl.getConfig().getLong("vergi.chunk-basina-gunluk", 10);
        for (Town t : new ArrayList<>(towns.values())) {
            if (!t.ruined && t.tax > 0) {
                for (UUID id : t.members) {
                    Resident m = residents.get(id);
                    if (m == null) continue;
                    Player mp = Bukkit.getPlayer(id);
                    if (m.balance >= t.tax) {
                        m.balance -= t.tax;
                        t.bank += t.tax;
                        dirty(m);
                        if (mp != null) pl.msg.send(mp, "vergi.odendi", "miktar", money(t.tax));
                    } else if (mp != null) {
                        pl.msg.send(mp, "vergi.odenemedi", "miktar", money(t.tax));
                    }
                }
            }
            long cost = countClaims(t.key) * perChunk;
            if (cost > 0) {
                if (t.bank >= cost && !t.ruined) {
                    t.bank -= cost;
                    notifyTown(t, "vergi.kasaba-odedi", "miktar", money(cost));
                } else {
                    t.debt += cost;
                    notifyTown(t, "vergi.kasaba-odeyemedi", "miktar", money(cost), "borc", money(t.debt));
                    if (!t.ruined) {
                        t.ruined = true;
                        broadcast("harabe.basladi", "kasaba", t.name, "konum", homeCoords(t));
                        pl.map.markDirty();
                    }
                }
            }
            settleDebt(t);
        }
    }
}
