package net.yedili.box;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/** %yedili_seviye%, %yedili_xp%, %yedili_para%, %yedili_para_ham%, %yedili_kill%, %yedili_olum%, %yedili_sure% */
final class Papi extends PlaceholderExpansion {
    private final YediliBox pl;

    Papi(YediliBox pl) { this.pl = pl; }

    static String parse(org.bukkit.entity.Player p, String s) { return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(p, s); }

    @Override public @NotNull String getIdentifier() { return "yedili"; }
    @Override public @NotNull String getAuthor() { return "YediliNETWORK"; }
    @Override public @NotNull String getVersion() { return "2.0.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer p, @NotNull String params) {
        if (p == null) return "";
        Data.PD d = pl.data.get(p.getUniqueId());
        return switch (params.toLowerCase()) {
            case "seviye" -> String.valueOf(pl.playerLevel(d.xp));
            case "xp" -> Data.fmt(d.xp);
            case "para" -> Data.fmt(d.coins);
            case "para_ham" -> String.valueOf(d.coins);
            case "kill" -> Data.fmt(d.kills);
            case "olum" -> Data.fmt(d.deaths);
            case "sure" -> (d.playMin / 60) + "sa " + (d.playMin % 60) + "dk";
            default -> params.toLowerCase().startsWith("rutbe_") ? pl.rutbePlaceholder(p, params.toLowerCase().substring(6)) : null;
        };
    }
}
