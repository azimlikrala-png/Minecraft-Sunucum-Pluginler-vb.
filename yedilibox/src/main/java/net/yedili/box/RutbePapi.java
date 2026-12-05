package net.yedili.box;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/** Eski Skript ile ayni: %rutbe_name%, %rutbe_isim%, %rutbe_puan% (+ %rutbe_kalan%). */
final class RutbePapi extends PlaceholderExpansion {
    private final YediliBox pl;

    RutbePapi(YediliBox pl) { this.pl = pl; }

    @Override public @NotNull String getIdentifier() { return "rutbe"; }
    @Override public @NotNull String getAuthor() { return "YediliNETWORK"; }
    @Override public @NotNull String getVersion() { return "2.0.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer p, @NotNull String params) {
        if (p == null) return "";
        return pl.rutbePlaceholder(p, params.toLowerCase());
    }
}
