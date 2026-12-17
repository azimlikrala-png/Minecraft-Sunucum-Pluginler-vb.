package net.yedili.towny;

import net.yedili.towny.Model.Resident;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.UUID;

/** Dahili ekonomi (Vault yok): bakiye, transfer, altin bozdurma, enflasyon. */
final class EconomyManager {
    private final YediliTowny pl;

    EconomyManager(YediliTowny pl) { this.pl = pl; }

    String unit() {
        String u = pl.getConfig().getString("ekonomi.para-birimi", "Para");
        return u == null || u.isBlank() || u.equalsIgnoreCase("Dinar") ? "Para" : u;
    }

    /** 1500 -> 1,5K ; 2300000 -> 2,3M ; 4100000000 -> 4,1B */
    String fmtShort(long n) {
        double a = Math.abs((double) n);
        String[] suf = {"", "K", "M", "B", "T"};
        int i = 0;
        double v = n;
        while (a >= 1000 && i < suf.length - 1) { a /= 1000; v /= 1000; i++; }
        String t = i == 0 ? Long.toString(n) : String.format(Locale.forLanguageTag("tr"), "%.1f", v);
        if (t.endsWith(",0")) t = t.substring(0, t.length() - 2);
        return t + suf[i];
    }

    /** PlaceholderAPI icin yesil kisa format. */
    String fmtShortGreen(long n) { return "\u00a7a" + fmtShort(n) + " " + unit(); }

    String fmt(long n) { return String.format(Locale.GERMANY, "%,d", n) + " " + unit(); }

    String fmtNum(long n) { return String.format(Locale.GERMANY, "%,d", n); }

    long bal(UUID id) {
        Resident r = pl.towns.residents.get(id);
        return r == null ? 0 : r.balance;
    }

    void add(Resident r, long amount) {
        r.balance += amount;
        pl.towns.dirty(r);
    }

    boolean take(Resident r, long amount) {
        if (r.balance < amount) return false;
        r.balance -= amount;
        pl.towns.dirty(r);
        return true;
    }

    /** Oyuncu bakiyeleri toplami. */
    long playerTotal() {
        long s = 0;
        for (Resident r : pl.towns.residents.values()) s += r.balance;
        return s;
    }

    long bankTotal() {
        long s = 0;
        for (Model.Town t : pl.towns.towns.values()) s += t.bank;
        return s;
    }

    long totalSupply() { return playerTotal() + bankTotal(); }

    // ------------------------------------------------------------------ enflasyon / altin kuru
    /** Enflasyon orani (ornek 0.12 = %12). Negatif deger deflasyon (az para). */
    double inflation() {
        double ref = Math.max(1, pl.getConfig().getDouble("altin.referans-arz", 100000));
        double k = pl.getConfig().getDouble("altin.enflasyon-katsayisi", 0.5);
        double infl = (totalSupply() / ref - 1.0) * k;
        return Math.max(-0.2, Math.min(5.0, infl));
    }

    double dailySalesEffect() {
        double sat = Math.max(1, pl.getConfig().getDouble("altin.gunluk-satis-doygunlugu", 2000));
        double max = pl.getConfig().getDouble("altin.gunluk-satis-max-etki", 0.25);
        return Math.min(max, pl.towns.stat("gold_sold_today", 0) / sat * max);
    }

    /** 1 altin kulcesinin guncel fiyati. */
    double goldRate() {
        double base = pl.getConfig().getDouble("altin.baz-fiyat", 10);
        double rate = base / (1.0 + inflation()) * (1.0 - dailySalesEffect());
        double min = base * pl.getConfig().getDouble("altin.min-carpan", 0.4);
        double max = base * pl.getConfig().getDouble("altin.max-carpan", 1.2);
        return Math.max(min, Math.min(max, rate));
    }

    void resetDaily() { pl.towns.setStat("gold_sold_today", 0); }

    /** Envanterdeki tum altin kulcelerini (ve bloklarini) bozdurur. */
    void sellGold(Player p) {
        Resident r = pl.towns.res(p);
        long ingots = 0;
        ItemStack[] inv = p.getInventory().getStorageContents();
        for (int i = 0; i < inv.length; i++) {
            ItemStack it = inv[i];
            if (it == null) continue;
            if (it.getType() == Material.GOLD_INGOT) { ingots += it.getAmount(); inv[i] = null; }
            else if (it.getType() == Material.GOLD_BLOCK) { ingots += 9L * it.getAmount(); inv[i] = null; }
        }
        if (ingots <= 0) { pl.msg.send(p, "altin.yok"); return; }
        p.getInventory().setStorageContents(inv);
        double rate = goldRate();
        long pay = (long) Math.floor(ingots * rate);
        add(r, pay);
        pl.towns.setStat("gold_sold_today", pl.towns.stat("gold_sold_today", 0) + ingots);
        pl.msg.send(p, "altin.bozduruldu", "adet", String.valueOf(ingots), "miktar", fmt(pay), "kur", String.format(Locale.US, "%.2f", rate));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    boolean transfer(Player from, String toName, long amount) {
        Resident a = pl.towns.res(from);
        Resident b = pl.towns.byName(toName);
        if (b == null) { pl.msg.send(from, "oyuncu.bulunamadi", "oyuncu", toName); return false; }
        if (b.id.equals(a.id)) { pl.msg.send(from, "ekonomi.kendine"); return false; }
        if (amount <= 0) { pl.msg.send(from, "ekonomi.gecersiz-miktar"); return false; }
        if (pl.settings != null && !pl.settings.get(b.id, "pay")) { pl.msg.sendRaw(from, "ekonomi.alma-kapali", "oyuncu", b.name); return false; }
        if (!take(a, amount)) { pl.msg.send(from, "ekonomi.yetersiz", "miktar", fmt(amount)); return false; }
        add(b, amount);
        pl.msg.send(from, "ekonomi.gonderildi", "miktar", fmt(amount), "oyuncu", b.name);
        Player bp = org.bukkit.Bukkit.getPlayer(b.id);
        if (bp != null) pl.msg.send(bp, "ekonomi.alindi", "miktar", fmt(amount), "oyuncu", a.name);
        return true;
    }

    static long parseAmount(String s) {
        try {
            s = s.toLowerCase(Locale.ROOT).replace(",", ".");
            double mult = 1;
            if (s.endsWith("k")) { mult = 1_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { mult = 1_000_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("b")) { mult = 1_000_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * mult;
            if (Double.isNaN(v) || Double.isInfinite(v) || v > 9e15) return -1;
            return (long) v;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
