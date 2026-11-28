package net.yedili.guard;

import org.slf4j.Logger;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Neon PostgreSQL yansıtması: site bu tablodan okur. Yerel dosya asıl kayıttır. */
final class Db {
    private final Logger log;
    private ExecutorService exec;
    private String url, user, pass;

    Db(Logger log) {
        this.log = log;
    }

    synchronized void configure(Config cfg, List<Punishment> existing) {
        shutdown();
        if (!cfg.dbEnabled) return;
        url = "jdbc:postgresql://" + cfg.dbHost + ":" + cfg.dbPort + "/" + cfg.dbName + "?sslmode=require";
        user = cfg.dbUser;
        pass = cfg.dbPass;
        exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "YediliGuard-DB");
            t.setDaemon(true);
            return t;
        });
        exec.submit(() -> {
            try (Connection c = connect(); Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS yg_records ("
                        + "pid BIGINT PRIMARY KEY,"
                        + "type TEXT NOT NULL,"
                        + "player_name TEXT NOT NULL,"
                        + "player_uuid TEXT,"
                        + "ip TEXT,"
                        + "actor TEXT NOT NULL,"
                        + "reason TEXT,"
                        + "category TEXT,"
                        + "channel TEXT,"
                        + "duration TEXT,"
                        + "permanent BOOLEAN NOT NULL DEFAULT false,"
                        + "server_name TEXT,"
                        + "detail TEXT,"
                        + "created_at TIMESTAMPTZ NOT NULL,"
                        + "expires_at TIMESTAMPTZ,"
                        + "active BOOLEAN NOT NULL DEFAULT true,"
                        + "removed_by TEXT,"
                        + "removed_at TIMESTAMPTZ)");
                st.execute("CREATE INDEX IF NOT EXISTS yg_records_created ON yg_records (created_at DESC)");
                // Site bunu okusun: IP, UUID ve yazilan ifade (detail) YOK
                st.execute("CREATE OR REPLACE VIEW yg_public_records AS SELECT pid AS id, type, player_name, actor, reason, category, "
                        + "CASE WHEN permanent THEN 'Kalıcı' ELSE duration END AS duration, permanent, server_name, created_at, expires_at, "
                        + "(active AND (permanent OR expires_at > now())) AS is_active, removed_by, removed_at FROM yg_records");
                log.info("Neon veritabani baglandi, tablolar hazir.");
            } catch (Exception ex) {
                log.error("Neon veritabani baglantisi basarisiz: {}", ex.getMessage());
                return;
            }
            for (Punishment p : existing) doUpsert(p);
        });
    }

    synchronized void shutdown() {
        if (exec != null) {
            exec.shutdown();
            exec = null;
        }
    }

    synchronized void upsert(Punishment p) {
        if (exec == null) return;
        exec.submit(() -> doUpsert(p));
    }

    private Connection connect() throws SQLException {
        Properties pr = new Properties();
        pr.setProperty("user", user);
        pr.setProperty("password", pass);
        Connection c = new org.postgresql.Driver().connect(url, pr);
        if (c == null) throw new SQLException("Baglanti kurulamadi: " + url);
        return c;
    }

    private void doUpsert(Punishment p) {
        String sql = "INSERT INTO yg_records (pid, type, player_name, player_uuid, ip, actor, reason, category, channel, duration, permanent, "
                + "server_name, detail, created_at, expires_at, active, removed_by, removed_at) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                + "ON CONFLICT (pid) DO UPDATE SET active = EXCLUDED.active, removed_by = EXCLUDED.removed_by, removed_at = EXCLUDED.removed_at";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, p.id);
            ps.setString(2, p.type);
            ps.setString(3, p.name == null ? (p.ip == null ? "-" : p.ip) : p.name);
            ps.setString(4, p.uuid);
            ps.setString(5, p.ip);
            ps.setString(6, p.actor);
            ps.setString(7, p.reason);
            ps.setString(8, p.category);
            ps.setString(9, p.channel);
            ps.setString(10, p.permanent() ? "Kalıcı" : Msg.fmt(p.expires - p.created));
            ps.setBoolean(11, p.permanent());
            ps.setString(12, p.server);
            ps.setString(13, p.detail);
            ps.setTimestamp(14, new Timestamp(p.created));
            if (p.permanent()) ps.setNull(15, Types.TIMESTAMP);
            else ps.setTimestamp(15, new Timestamp(p.expires));
            ps.setBoolean(16, p.active);
            ps.setString(17, p.removedBy);
            if (p.removedAt == 0) ps.setNull(18, Types.TIMESTAMP);
            else ps.setTimestamp(18, new Timestamp(p.removedAt));
            ps.executeUpdate();
        } catch (Exception ex) {
            log.error("Veritabanina yazilamadi (#{}): {}", p.id, ex.getMessage());
        }
    }
}
