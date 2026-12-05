package net.yedili.towny;

import org.bukkit.Bukkit;

/** Canli web haritasi (Squaremap) baglantisi. Squaremap yoksa hicbir sey yapmaz. */
final class MapHookManager {
    private final YediliTowny pl;
    private boolean dirty = true;
    private Object hook;

    MapHookManager(YediliTowny pl) { this.pl = pl; }

    void init() {
        if (!pl.getConfig().getBoolean("harita.squaremap", true)) return;
        if (Bukkit.getPluginManager().getPlugin("squaremap") == null) {
            pl.getLogger().info("Squaremap bulunamadi: canli harita katmani kapali (eklenti yuklenirse sonraki acilista baglanir).");
            return;
        }
        try {
            hook = new SquaremapHook(pl);
            pl.getLogger().info("Squaremap'e baglandi: kasaba katmani haritaya cizilecek.");
        } catch (Throwable t) {
            pl.getLogger().warning("Squaremap baglantisi kurulamadi: " + t);
            hook = null;
        }
    }

    void markDirty() { dirty = true; }

    boolean active() { return hook != null; }

    void tick(boolean force) {
        if (hook == null || !(dirty || force)) return;
        dirty = false;
        try {
            ((SquaremapHook) hook).update();
        } catch (Throwable t) {
            pl.getLogger().warning("Harita guncellenemedi: " + t);
        }
    }

    void shutdown() {
        if (hook == null) return;
        try { ((SquaremapHook) hook).unregister(); } catch (Throwable ignored) { }
        hook = null;
    }
}
