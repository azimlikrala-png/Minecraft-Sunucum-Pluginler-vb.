package net.yedili.box;

import org.bukkit.Location;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/** WorldGuard bolge kontrolu (yansima ile; WorldGuard yoksa hep false). */
final class Regions {
    private static boolean tried, ok;
    private static Method getInstance, getPlatform, getRegionContainer, createQuery, adapt, getApplicable, getId;

    private static void init(Logger log) {
        if (tried) return;
        tried = true;
        try {
            Class<?> wg = Class.forName("com.sk89q.worldguard.WorldGuard");
            Class<?> platform = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform");
            Class<?> container = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer");
            Class<?> query = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery");
            Class<?> ba = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Class<?> weLoc = Class.forName("com.sk89q.worldedit.util.Location");
            Class<?> region = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion");
            getInstance = wg.getMethod("getInstance");
            getPlatform = wg.getMethod("getPlatform");
            getRegionContainer = platform.getMethod("getRegionContainer");
            createQuery = container.getMethod("createQuery");
            adapt = ba.getMethod("adapt", Location.class);
            getApplicable = query.getMethod("getApplicableRegions", weLoc);
            getId = region.getMethod("getId");
            ok = true;
        } catch (Throwable t) {
            log.info("WorldGuard bulunamadi veya uyumsuz; bolge kontrolu kapali (" + t.getClass().getSimpleName() + ").");
        }
    }

    /** Bolge adi verilen kelimeyi iceren herhangi bir bolgede mi (ornek: "afk"). */
    static boolean anyContains(Location loc, String needle, Logger log) {
        init(log);
        if (!ok) return false;
        try {
            Object inst = getInstance.invoke(null);
            Object plat = getPlatform.invoke(inst);
            Object cont = getRegionContainer.invoke(plat);
            Object q = createQuery.invoke(cont);
            Object set = getApplicable.invoke(q, adapt.invoke(null, loc));
            for (Object r : (Iterable<?>) set)
                if (String.valueOf(getId.invoke(r)).toLowerCase(Locale.ROOT).contains(needle)) return true;
        } catch (Throwable t) {
            log.warning("Bolge kontrolu hatasi: " + t);
        }
        return false;
    }

    static boolean inAny(Location loc, Set<String> names, Logger log) {
        if (names.isEmpty()) return false;
        init(log);
        if (!ok) return false;
        try {
            Object inst = getInstance.invoke(null);
            Object plat = getPlatform.invoke(inst);
            Object cont = getRegionContainer.invoke(plat);
            Object q = createQuery.invoke(cont);
            Object wl = adapt.invoke(null, loc);
            Object set = getApplicable.invoke(q, wl);
            for (Object r : (Iterable<?>) set) {
                String id = String.valueOf(getId.invoke(r)).toLowerCase(Locale.ROOT);
                if (names.contains(id)) return true;
            }
        } catch (Throwable t) {
            log.warning("Bolge kontrolu hatasi: " + t);
        }
        return false;
    }
}
