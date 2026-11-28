package net.yedili.guard;

import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Cezaların kalıcı deposu (plugins/yediliguard/punishments.tsv). Neon sadece yansıtma. */
final class Store {
    private final Path file;
    private final Path playersFile;
    private final Logger log;
    private final List<Punishment> all = new ArrayList<>();
    private final CopyOnWriteArrayList<Punishment> live = new CopyOnWriteArrayList<>();
    private final Map<String, String[]> players = new ConcurrentHashMap<>(); // lower name -> {name, uuid, ip}
    private long seq = 0;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "YediliGuard-IO");
        t.setDaemon(true);
        return t;
    });

    Store(Path dir, Logger log) {
        this.file = dir.resolve("punishments.tsv");
        this.playersFile = dir.resolve("players.tsv");
        this.log = log;
    }

    // ---------------- yükleme / kaydetme ----------------
    synchronized void load() {
        all.clear();
        live.clear();
        players.clear();
        try {
            if (Files.exists(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (line.isBlank()) continue;
                    Punishment p = parse(line);
                    if (p == null) continue;
                    all.add(p);
                    seq = Math.max(seq, p.id);
                    if ((p.isBan() || p.isMute()) && p.active) live.add(p);
                }
            }
            if (Files.exists(playersFile)) {
                for (String line : Files.readAllLines(playersFile, StandardCharsets.UTF_8)) {
                    String[] f = line.split("\t", -1);
                    if (f.length >= 3) players.put(f[0].toLowerCase(Locale.ROOT), new String[]{f[0], f[1], f[2]});
                }
            }
        } catch (IOException ex) {
            log.error("Ceza dosyasi okunamadi: {}", ex.getMessage());
        }
        log.info("{} ceza kaydi, {} oyuncu yuklendi.", all.size(), players.size());
    }

    private synchronized void saveAsync() {
        StringBuilder sb = new StringBuilder();
        for (Punishment p : all) sb.append(serialize(p)).append('\n');
        String data = sb.toString();
        io.submit(() -> write(file, data));
    }

    private void savePlayersAsync() {
        StringBuilder sb = new StringBuilder();
        for (String[] p : players.values()) sb.append(p[0]).append('\t').append(p[1]).append('\t').append(p[2]).append('\n');
        String data = sb.toString();
        io.submit(() -> write(playersFile, data));
    }

    private void write(Path target, String data) {
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, data, StandardCharsets.UTF_8);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            log.error("Dosya yazilamadi ({}): {}", target.getFileName(), ex.getMessage());
        }
    }

    void shutdown() {
        io.shutdown();
        try {
            io.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------- kayıt ekleme / kaldırma ----------------
    synchronized Punishment add(Punishment p) {
        p.id = ++seq;
        all.add(p);
        if (p.isBan() || p.isMute()) live.add(p);
        saveAsync();
        return p;
    }

    synchronized void markRemoved(Punishment p, String by) {
        p.active = false;
        p.removedBy = by;
        p.removedAt = System.currentTimeMillis();
        live.remove(p);
        saveAsync();
    }

    synchronized List<Punishment> snapshotAll() {
        return new ArrayList<>(all);
    }

    synchronized Punishment byId(long id) {
        for (Punishment p : all) if (p.id == id) return p;
        return null;
    }

    /** Oyuncuya ait tüm kayıtlar (eskiden yeniye). IP cezaları da dahil (ip eşleşirse). */
    synchronized List<Punishment> history(String name) {
        List<Punishment> out = new ArrayList<>();
        for (Punishment p : all) {
            if (p.name != null && p.name.equalsIgnoreCase(name)) out.add(p);
        }
        return out;
    }

    // ---------------- sorgular ----------------
    Punishment activeBan(String name, String uuid, String ip) {
        return find(name, uuid, ip, Punishment.BAN, Punishment.IPBAN);
    }

    Punishment activeMute(String name, String uuid, String ip) {
        return find(name, uuid, ip, Punishment.MUTE, Punishment.IPMUTE);
    }

    private Punishment find(String name, String uuid, String ip, String plain, String ipType) {
        long now = System.currentTimeMillis();
        for (Punishment p : live) {
            if (!p.live(now)) {
                if (p.active && p.expires != 0 && p.expires <= now) live.remove(p); // süresi dolmuş
                continue;
            }
            if (p.type.equals(plain)) {
                if (name != null && p.name != null && p.name.equalsIgnoreCase(name)) return p;
                if (uuid != null && uuid.equals(p.uuid)) return p;
            } else if (p.type.equals(ipType)) {
                if (ip != null && ip.equals(p.ip)) return p;
                if (name != null && p.name != null && p.name.equalsIgnoreCase(name)) return p;
            }
        }
        return null;
    }

    /** /unban /unmute için: ad, uuid veya IP ile eşleşen aktif kayıtlar. */
    List<Punishment> liveMatching(String key, Set<String> types) {
        long now = System.currentTimeMillis();
        List<Punishment> out = new ArrayList<>();
        for (Punishment p : live) {
            if (!types.contains(p.type) || !p.live(now)) continue;
            if ((p.name != null && p.name.equalsIgnoreCase(key)) || (p.ip != null && p.ip.equals(key))
                    || (p.uuid != null && p.uuid.equalsIgnoreCase(key))) out.add(p);
        }
        return out;
    }

    // ---------------- oyuncu / IP hafızası ----------------
    void remember(String name, String uuid, String ip) {
        String[] old = players.put(name.toLowerCase(Locale.ROOT), new String[]{name, uuid, ip == null ? "" : ip});
        if (old == null || !old[2].equals(ip == null ? "" : ip) || !old[1].equals(uuid)) savePlayersAsync();
    }

    /** {ad, uuid, ip} veya null */
    String[] known(String name) {
        return players.get(name.toLowerCase(Locale.ROOT));
    }

    // ---------------- TSV ----------------
    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static String serialize(Punishment p) {
        return String.join("\t", String.valueOf(p.id), esc(p.type), esc(p.name), esc(p.uuid), esc(p.ip), esc(p.actor),
                esc(p.reason), esc(p.category), esc(p.channel), esc(p.server), esc(p.detail), String.valueOf(p.created),
                String.valueOf(p.expires), p.active ? "1" : "0", esc(p.removedBy), String.valueOf(p.removedAt));
    }

    private Punishment parse(String line) {
        try {
            String[] f = line.split("\t", -1);
            if (f.length < 16) return null;
            Punishment p = new Punishment();
            p.id = Long.parseLong(f[0]);
            p.type = unesc(f[1]);
            p.name = nullIfEmpty(unesc(f[2]));
            p.uuid = nullIfEmpty(unesc(f[3]));
            p.ip = nullIfEmpty(unesc(f[4]));
            p.actor = unesc(f[5]);
            p.reason = unesc(f[6]);
            p.category = nullIfEmpty(unesc(f[7]));
            p.channel = nullIfEmpty(unesc(f[8]));
            p.server = nullIfEmpty(unesc(f[9]));
            p.detail = nullIfEmpty(unesc(f[10]));
            p.created = Long.parseLong(f[11]);
            p.expires = Long.parseLong(f[12]);
            p.active = f[13].equals("1");
            p.removedBy = nullIfEmpty(unesc(f[14]));
            p.removedAt = Long.parseLong(f[15]);
            return p;
        } catch (Exception ex) {
            log.warn("Bozuk ceza satiri atlandi: {}", ex.getMessage());
            return null;
        }
    }

    private static String nullIfEmpty(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
