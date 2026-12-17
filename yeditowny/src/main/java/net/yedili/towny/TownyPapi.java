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
                case "bakiye_kisa": case "bakiye_format": return pl.eco.fmtShortGreen(r == null ? 0 : r.balance);
                case "kasaba_banka_kisa": case "kasaba_banka_format": return t == null ? "\u00a7a0 " + pl.eco.unit() : pl.eco.fmtShortGreen(t.bank);
                case "kasaba_aktif": return t == null ? "0" : String.valueOf(pl.towns.online(t).size());
                case "kasaba_cevrimdisi": return t == null ? "0" : String.valueOf(t.members.size() - pl.towns.online(t).size());
                case "kasaba_aktif_uye": return t == null ? "0" : pl.towns.online(t).size() + "/" + t.members.size();
                case "savas_kazanilan": return t == null ? "0" : String.valueOf(pl.towns.stat("win:" + t.key, 0));
                case "savas_kaybedilen": return t == null ? "0" : String.valueOf(pl.towns.stat("loss:" + t.key, 0));
                case "savas_toplam": return t == null ? "0" : String.valueOf(pl.towns.stat("win:" + t.key, 0) + pl.towns.stat("loss:" + t.key, 0));
                case "savas_kazandigim": return String.valueOf(pl.towns.stat("pwin:" + p.getUniqueId(), 0));
                case "savas_oldurme": return String.valueOf(pl.towns.stat("pk:" + p.getUniqueId(), 0));
                case "savas_kalan": {
                    Model.War w = t == null ? null : pl.wars.warOf(t.key);
                    return w == null ? "-" : WarManager.fmtTime(w.end - System.currentTimeMillis());
                }
                case "savas_rakip": {
                    Model.War w = t == null ? null : pl.wars.warOf(t.key);
                    if (w == null) return "-";
                    Town o = pl.towns.towns.get(w.attacker.equals(t.key) ? w.defender : w.attacker);
                    return o == null ? "-" : o.name;
                }
                case "savas_skor": {
                    Model.War w = t == null ? null : pl.wars.warOf(t.key);
                    if (w == null) return "-";
                    return w.attacker.equals(t.key) ? w.atkKills + "-" + w.defKills : w.defKills + "-" + w.atkKills;
                }
                case "ulus_kasaba": {
                    Nation n = pl.towns.nationOf(t);
                    return n == null ? "0" : String.valueOf(n.towns.size());
                }
                case "ulus_uye": {
                    Nation n = pl.towns.nationOf(t);
                    if (n == null) return "0";
                    int c = 0;
                    for (String tk : n.towns) { Town x = pl.towns.towns.get(tk); if (x != null) c += x.members.size(); }
                    return String.valueOf(c);
                }
                case "ulus_aktif": {
                    Nation n = pl.towns.nationOf(t);
                    if (n == null) return "0";
                    int c = 0;
                    for (String tk : n.towns) { Town x = pl.towns.towns.get(tk); if (x != null) c += pl.towns.online(x).size(); }
                    return String.valueOf(c);
                }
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
