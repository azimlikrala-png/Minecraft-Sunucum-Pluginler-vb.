package net.yedili.towny;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Veritabani yoneticisi: Neon PostgreSQL veya SQLite, HikariCP havuzu, tum yazmalar asenkron. */
final class Database {
    interface RowReader { void row(ResultSet rs) throws SQLException; }

    private final YediliTowny pl;
    private HikariDataSource ds;
    private final ExecutorService ex = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "YediliTowny-DB");
        t.setDaemon(true);
        return t;
    });
    boolean postgres;

    Database(YediliTowny pl) { this.pl = pl; }

    boolean connect() {
        String type = pl.getConfig().getString("database.type", "SQLITE").toUpperCase();
        if (type.equals("POSTGRESQL") || type.equals("POSTGRES")) {
            try {
                openPostgres();
                postgres = true;
                createSchema();
                pl.getLogger().info("Neon/PostgreSQL veritabanina baglandi.");
                return true;
            } catch (Exception e) {
                pl.getLogger().severe("PostgreSQL baglantisi kurulamadi: " + e.getMessage());
                closePool();
                if (!pl.getConfig().getBoolean("database.fallback-sqlite", true)) return false;
                pl.getLogger().warning("SQLite'a geciliyor (gecici). Veriler yerel dosyaya yazilacak.");
            }
        }
        try {
            openSqlite();
            postgres = false;
            createSchema();
            pl.getLogger().info("SQLite veritabani hazir.");
            return true;
        } catch (Exception e) {
            pl.getLogger().severe("SQLite acilamadi: " + e.getMessage());
            return false;
        }
    }

    private void openPostgres() throws Exception {
        ConfigurationSection c = pl.getConfig().getConfigurationSection("database.postgresql");
        if (c == null) throw new IllegalStateException("database.postgresql bolumu yok");
        String url = c.getString("url", "");
        if (url == null || url.isBlank()) {
            url = "jdbc:postgresql://" + c.getString("host") + ":" + c.getInt("port", 5432) + "/" + c.getString("database")
                    + "?sslmode=" + c.getString("ssl-mode", "require") + c.getString("ek-parametreler", "");
        }
        HikariConfig hc = new HikariConfig();
        hc.setPoolName("YediliTowny-PG");
        hc.setDriverClassName("org.postgresql.Driver");
        hc.setJdbcUrl(url);
        hc.setUsername(c.getString("user"));
        hc.setPassword(c.getString("password"));
        hc.setMaximumPoolSize(Math.max(2, c.getInt("havuz-boyutu", 4)));
        hc.setMinimumIdle(1);
        hc.setConnectionTimeout(10000);
        hc.setIdleTimeout(120000);
        hc.setMaxLifetime(600000);
        hc.setKeepaliveTime(60000);
        ds = new HikariDataSource(hc);
        try (Connection cn = ds.getConnection()) { cn.isValid(5); }
    }

    private void openSqlite() throws Exception {
        pl.getDataFolder().mkdirs();
        File f = new File(pl.getDataFolder(), pl.getConfig().getString("database.sqlite.dosya", "data.db"));
        HikariConfig hc = new HikariConfig();
        hc.setPoolName("YediliTowny-SQLite");
        hc.setDriverClassName("org.sqlite.JDBC");
        hc.setJdbcUrl("jdbc:sqlite:" + f.getAbsolutePath());
        hc.setMaximumPoolSize(1);
        hc.setConnectionTimeout(10000);
        ds = new HikariDataSource(hc);
        try (Connection cn = ds.getConnection()) { cn.isValid(5); }
    }

    private void createSchema() throws SQLException {
        String[] ddl = {
            "CREATE TABLE IF NOT EXISTS residents (rid TEXT PRIMARY KEY, name TEXT, town TEXT, town_rank TEXT, nation_rank TEXT, job TEXT, balance BIGINT, job_changed BIGINT)",
            "CREATE TABLE IF NOT EXISTS towns (tkey TEXT PRIMARY KEY, name TEXT, mayor TEXT, nation TEXT, bank BIGINT, debt BIGINT, tax BIGINT, ruined INTEGER, alarm INTEGER, created BIGINT, home_world TEXT, home_x INTEGER, home_z INTEGER)",
            "CREATE TABLE IF NOT EXISTS nations (nkey TEXT PRIMARY KEY, name TEXT, king TEXT, capital TEXT)",
            "CREATE TABLE IF NOT EXISTS claims (world TEXT, cx INTEGER, cz INTEGER, town TEXT, owner TEXT, price BIGINT, PRIMARY KEY (world, cx, cz))",
            "CREATE TABLE IF NOT EXISTS stats (k TEXT PRIMARY KEY, v BIGINT)",
            "CREATE TABLE IF NOT EXISTS afk_zones (name TEXT PRIMARY KEY, world TEXT, x1 INTEGER, y1 INTEGER, z1 INTEGER, x2 INTEGER, y2 INTEGER, z2 INTEGER)",
            // Web sitesi bu tabloyu dogrudan okuyabilir: durum = 'DEVAM_EDIYOR' veya 'BITTI'
            "CREATE TABLE IF NOT EXISTS active_wars (id TEXT PRIMARY KEY, saldiran_kasaba TEXT, savunan_kasaba TEXT, baslangic_zamani BIGINT, bitis_zamani BIGINT, durum TEXT)"
        };
        try (Connection cn = ds.getConnection(); Statement st = cn.createStatement()) {
            for (String s : ddl) st.execute(s);
        }
        // sonradan eklenen sutunlar (varsa hata yok sayilir)
        for (String alter : new String[]{
                "ALTER TABLE residents ADD COLUMN perms INTEGER DEFAULT -1",
                "ALTER TABLE towns ADD COLUMN perm_sakin INTEGER DEFAULT 31",
                "ALTER TABLE towns ADD COLUMN perm_yardimci INTEGER DEFAULT 31",
                "ALTER TABLE towns ADD COLUMN spawn_x INTEGER", "ALTER TABLE towns ADD COLUMN spawn_y INTEGER", "ALTER TABLE towns ADD COLUMN spawn_z INTEGER"}) {
            try (Connection cn = ds.getConnection(); Statement st = cn.createStatement()) { st.execute(alter); } catch (SQLException ignored) { }
        }
    }

    /** Senkron okuma (sadece acilista kullanilir). */
    void query(String sql, RowReader rr) {
        try (Connection cn = ds.getConnection(); PreparedStatement ps = cn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rr.row(rs);
        } catch (SQLException e) {
            pl.getLogger().severe("Sorgu hatasi (" + sql + "): " + e.getMessage());
        }
    }

    /** Asenkron yazma: parametreler ana thread'de kopyalanir. */
    void update(String sql, Object... params) {
        final Object[] p = params.clone();
        ex.execute(() -> run(sql, p));
    }

    private void run(String sql, Object[] p) {
        try (Connection cn = ds.getConnection(); PreparedStatement ps = cn.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) {
                Object o = p[i];
                if (o == null) ps.setObject(i + 1, null, java.sql.Types.NULL);
                else if (o instanceof Long l) ps.setLong(i + 1, l);
                else if (o instanceof Integer n) ps.setInt(i + 1, n);
                else if (o instanceof Boolean b) ps.setInt(i + 1, b ? 1 : 0);
                else ps.setString(i + 1, o.toString());
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            pl.getLogger().warning("Veritabani yazma hatasi: " + e.getMessage());
        }
    }

    private void closePool() {
        if (ds != null && !ds.isClosed()) ds.close();
        ds = null;
    }

    void close(boolean waitWrites) {
        ex.shutdown();
        try { if (waitWrites) ex.awaitTermination(20, TimeUnit.SECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        if (ds != null && !ds.isClosed()) ds.close();
    }
}
