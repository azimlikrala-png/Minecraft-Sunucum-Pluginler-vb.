package net.yedili.oneblock;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

final class Papi extends PlaceholderExpansion {
    private final YediliOneBlock pl;

    Papi(YediliOneBlock pl) {
        this.pl = pl;
    }

    @Override
    public String getIdentifier() {
        return "yedilioneblock";
    }

    @Override
    public String getAuthor() {
        return "Yedili";
    }

    @Override
    public String getVersion() {
        return pl.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) return "";
        double b = pl.eco().get(player.getUniqueId());
        return switch (params.toLowerCase()) {
            case "bakiye", "balance" -> Money.fmt(b);
            case "bakiye_ham", "balance_raw" -> String.valueOf((long) b);
            case "bakiye_tam", "balance_full" -> Money.full(b);
            case "bakiye_sembol" -> pl.cur() + Money.fmt(b);
            default -> null;
        };
    }
}
