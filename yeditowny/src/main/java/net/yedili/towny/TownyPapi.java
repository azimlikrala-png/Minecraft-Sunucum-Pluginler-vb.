package net.yedili.towny;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.yedili.towny.Model.*;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * %yeditowny_bakiye% %yeditowny_bakiye_ham% %yeditowny_kasaba% %yeditowny_kasaba_banka% %yeditowny_kasaba_uye%
 * %yeditowny_kasaba_seviye% (Köy/İlçe/Şehir/İl/Ülke/Kıta) %yeditowny_kasaba_claim_maliyet% %yeditowny_kasaba_arazi% %yeditowny_kasaba_borc% %yeditowny_kasaba_durum% %yeditowny_rutbe% %yeditowny_baskan%
 * %yeditowny_ulus% %yeditowny_ulus_rutbe% %yeditowny_meslek% %yeditowny_savasta% %yeditowny_altin_kur% %yeditowny_enflasyon%
 */
final class TownyPapi extends PlaceholderExpansion {
    private final YediliTowny pl;

    TownyPapi(YediliTowny pl) { this.pl = pl; }

    @Override public @NotNull String getIdentifier() { return "yeditowny"; }
    @Override public @NotNull String getAuthor() { return "YediliNETWORK"; }
    @Override public @NotNull String getVersion() { return "1.0.0"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer p, @NotNull String params) {
        String k = params.toLowerCase(Locale.ROOT);
        try {
            switch (k) {
                case "altin_kur": return String.format(Locale.US, "%.2f", pl.eco.goldRate());
                case "enflasyon": return String.format(Locale.US, "%.1f", pl.eco.inflation() * 100.0);
                default: break;
            }
            if (p == null) return "";
            Resident r = pl.towns.residents.get(p.getUniqueId());
            Town t = pl.towns.townOf(r);
            String yok = pl.msg.raw("meslek.yok");
            switch (k) {
                case "bakiye": return pl.eco.fmt(r == null ? 0 : r.balance);
                case "bakiye_ham": return String.valueOf(r == null ? 0 : r.balance);
                case "meslek": return r == null ? yok : pl.jobs.jobName(r.job);
                case "kasaba": return t == null ? yok : t.name;
                case "kasaba_banka": return t == null ? "0" : pl.eco.fmt(t.bank);
                case "kasaba_banka_ham": return t == null ? "0" : String.valueOf(t.bank);
                case "kasaba_borc": return t == null ? "0" : pl.eco.fmt(t.debt);
                case "kasaba_uye": return t == null ? "0" : String.valueOf(t.members.size());
                case "kasaba_arazi": return t == null ? "0" : String.valueOf(pl.towns.countClaims(t.key));
                case "kasaba_limit": return t == null ? "0" : pl.towns.limitText(t);
                case "kasaba_seviye": return t == null ? yok : pl.towns.levelName(t);
                case "kasaba_claim_maliyet": return t == null ? "0" : pl.eco.fmt(pl.towns.claimCost(t));
                case "kasaba_durum":
                    if (t == null) return yok;
                    return pl.msg.raw(t.ruined ? "durum.yagma" : pl.wars.inWar(t.key) ? "durum.savas" : "durum.korumali");
                case "savasta": return t != null && pl.wars.inWar(t.key) ? "Evet" : "Hayır";
                case "rutbe": return r == null || t == null ? yok : pl.msg.rank(r.rank);
                case "baskan": {
                    if (t == null) return yok;
                    Resident m = pl.towns.residents.get(t.mayor);
                    return m == null ? yok : m.name;
                }
                case "ulus": {
                    Nation n = pl.towns.nationOf(t);
                    return n == null ? yok : n.name;
                }
                case "ulus_rutbe": {
                    Nation n = pl.towns.nationOf(t);
                    if (n == null || r == null) return yok;
                    if (p.getUniqueId().equals(n.king)) return pl.msg.raw("rutbe.kral");
                    return n.viziers.contains(p.getUniqueId()) ? pl.msg.raw("rutbe.vezir") : yok;
                }
                default: return null;
            }
        } catch (Throwable e) {
            return "";
        }
    }
}
