package net.yedili.towny;

import net.yedili.towny.Model.Claim;
import net.yedili.towny.Model.Nation;
import net.yedili.towny.Model.Town;
import org.bukkit.Bukkit;
import org.bukkit.World;
import xyz.jpenilla.squaremap.api.BukkitAdapter;
import xyz.jpenilla.squaremap.api.Key;
import xyz.jpenilla.squaremap.api.MapWorld;
import xyz.jpenilla.squaremap.api.Point;
import xyz.jpenilla.squaremap.api.Squaremap;
import xyz.jpenilla.squaremap.api.SquaremapProvider;
import xyz.jpenilla.squaremap.api.marker.Marker;
import xyz.jpenilla.squaremap.api.marker.MarkerOptions;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import xyz.jpenilla.squaremap.api.SimpleLayerProvider;

/** Squaremap API: sahiplenilen chunk'lar renkli cizilir, her kasabanin merkezinde isim etiketi gorunur. */
final class SquaremapHook {
    private static final Key LAYER = Key.of("yeditilowny_kasabalar");

    private final YediliTowny pl;
    private final Squaremap api;
    private final Map<String, SimpleLayerProvider> providers = new HashMap<>();
    private final Set<String> iconsTried = new HashSet<>();

    SquaremapHook(YediliTowny pl) {
        this.pl = pl;
        this.api = SquaremapProvider.get();
        System.setProperty("java.awt.headless", "true");
    }

    private static String n(int v) { return v < 0 ? "m" + (-v) : String.valueOf(v); }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String strip(String s) { return s.replaceAll("(?i)&[0-9a-fk-or]", ""); }

    private Color townColor(Town t) {
        boolean red = t.ruined || pl.wars.inWar(t.key);
        if (red) {
            try { return Color.decode(pl.getConfig().getString("harita.renk-yagma", "#FF0000")); } catch (Exception e) { return Color.RED; }
        }
        float hue = ((t.key.hashCode() & 0xFFFF) / 65535f);
        return Color.getHSBColor(hue, 0.65f, 0.9f);
    }

    private String tooltip(Town t) {
        Nation nat = pl.towns.nationOf(t);
        Model.Resident mayor = pl.towns.residents.get(t.mayor);
        String statusColor = t.ruined || pl.wars.inWar(t.key) ? "#d00000" : "#2a9d2a";
        return "<div style='font-family:sans-serif;font-size:13px'><b style='font-size:15px'>" + esc(t.name) + "</b><br>"
                + esc(pl.msg.raw("harita.ulus")) + ": " + esc(nat == null ? strip(pl.msg.raw("ulus.yok")) : nat.name) + "<br>"
                + esc(pl.msg.raw("harita.baskan")) + ": " + esc(mayor == null ? "?" : mayor.name) + "<br>"
                + esc(pl.msg.raw("harita.uye")) + ": " + t.members.size() + "<br>"
                + esc(pl.msg.raw("harita.banka")) + ": " + esc(pl.eco.fmt(t.bank)) + "<br>"
                + esc(pl.msg.raw("harita.durum")) + ": <b style='color:" + statusColor + "'>" + esc(strip(pl.towns.status(t))) + "</b></div>";
    }

    private SimpleLayerProvider provider(String world, MapWorld mw) {
        return providers.computeIfAbsent(world, k -> {
            SimpleLayerProvider p = SimpleLayerProvider.builder(pl.getConfig().getString("harita.katman-adi", "Kasabalar"))
                    .showControls(true).defaultHidden(false).layerPriority(5).zIndex(250).build();
            if (mw.layerRegistry().hasEntry(LAYER)) mw.layerRegistry().unregister(LAYER);
            mw.layerRegistry().register(LAYER, p);
            return p;
        });
    }

    void update() {
        Map<String, java.util.List<Claim>> byWorld = new HashMap<>();
        for (Claim c : pl.towns.claims.values()) byWorld.computeIfAbsent(c.key.world(), k -> new java.util.ArrayList<>()).add(c);
        double fill = pl.getConfig().getDouble("harita.doluluk", 0.35);
        Set<String> worlds = new HashSet<>(byWorld.keySet());
        worlds.addAll(providers.keySet());
        for (String wn : worlds) {
            World bw = Bukkit.getWorld(wn);
            if (bw == null) continue;
            MapWorld mw = api.getWorldIfEnabled(BukkitAdapter.worldIdentifier(bw)).orElse(null);
            if (mw == null) continue;
            SimpleLayerProvider p = provider(wn, mw);
            p.clearMarkers();
            for (Claim c : byWorld.getOrDefault(wn, java.util.List.of())) {
                Town t = pl.towns.towns.get(c.town);
                if (t == null) continue;
                Color col = townColor(t);
                int x = c.key.x() * 16, z = c.key.z() * 16;
                Marker r = Marker.rectangle(Point.of(x, z), Point.of(x + 16, z + 16));
                r.markerOptions(MarkerOptions.builder().strokeColor(col).strokeWeight(2).strokeOpacity(0.9)
                        .fillColor(col).fillOpacity(fill).clickTooltip(tooltip(t)).hoverTooltip(esc(t.name)).build());
                p.addMarker(Key.of("c_" + n(c.key.x()) + "_" + n(c.key.z())), r);
            }
            for (Town t : pl.towns.towns.values()) {
                if (!wn.equals(t.homeWorld)) continue;
                Point center = Point.of(t.homeX * 16 + 8, t.homeZ * 16 + 8);
                Key ik = labelIcon(t.name);
                Marker m;
                if (ik != null) {
                    BufferedImage img = labelImage(t.name);
                    m = Marker.icon(center, ik, img == null ? 64 : img.getWidth(), img == null ? 18 : img.getHeight());
                } else {
                    m = Marker.circle(center, 5);
                }
                m.markerOptions(MarkerOptions.builder().strokeColor(Color.WHITE).fillColor(townColor(t)).fillOpacity(0.9)
                        .clickTooltip(tooltip(t)).hoverTooltip(esc(t.name)).build());
                p.addMarker(Key.of("t_" + Integer.toHexString(t.key.hashCode())), m);
            }
        }
    }

    // ------------------------------------------------------------------ isim etiketi (icon)
    private final Map<String, BufferedImage> images = new HashMap<>();

    private BufferedImage labelImage(String name) {
        if (images.containsKey(name)) return images.get(name);
        BufferedImage out = null;
        try {
            Font f = new Font("SansSerif", Font.BOLD, 14);
            BufferedImage tmp = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g0 = tmp.createGraphics();
            FontMetrics fm = g0.getFontMetrics(f);
            int w = fm.stringWidth(name) + 12, h = fm.getHeight() + 4;
            g0.dispose();
            out = new BufferedImage(Math.max(24, w), h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(f);
            int y = fm.getAscent() + 2;
            g.setColor(new Color(0, 0, 0, 200));
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(name, 6 + dx, y + dy);
            g.setColor(Color.WHITE);
            g.drawString(name, 6, y);
            g.dispose();
        } catch (Throwable t) {
            out = null;
        }
        images.put(name, out);
        return out;
    }

    private Key labelIcon(String name) {
        String k = "yt_" + Integer.toHexString(name.hashCode());
        Key key = Key.of(k);
        if (api.iconRegistry().hasEntry(key)) return key;
        if (!iconsTried.add(k)) return null;
        BufferedImage img = labelImage(name);
        if (img == null) return null;
        try {
            api.iconRegistry().register(key, img);
            return key;
        } catch (Throwable t) {
            return null;
        }
    }

    void unregister() {
        for (World w : Bukkit.getWorlds()) {
            api.getWorldIfEnabled(BukkitAdapter.worldIdentifier(w)).ifPresent(mw -> {
                if (mw.layerRegistry().hasEntry(LAYER)) mw.layerRegistry().unregister(LAYER);
            });
        }
        providers.clear();
    }
}
