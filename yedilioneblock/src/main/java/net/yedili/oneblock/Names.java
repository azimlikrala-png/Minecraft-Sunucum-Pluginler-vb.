package net.yedili.oneblock;

import java.util.Locale;
import java.util.Map;

final class Names {
    private Names() {}

    private static final Map<String, String> EN = Map.ofEntries(
            Map.entry("protection", "Koruma"), Map.entry("fire_protection", "Ateş Koruması"),
            Map.entry("feather_falling", "Hafif Düşüş"), Map.entry("blast_protection", "Patlama Koruması"),
            Map.entry("projectile_protection", "Mermi Koruması"), Map.entry("respiration", "Solunum"),
            Map.entry("aqua_affinity", "Su Yakınlığı"), Map.entry("thorns", "Dikenler"),
            Map.entry("depth_strider", "Derinlik Gezgini"), Map.entry("frost_walker", "Don Yürüyüşü"),
            Map.entry("binding_curse", "Bağlanma Laneti"), Map.entry("sharpness", "Keskinlik"),
            Map.entry("smite", "Yıkım"), Map.entry("bane_of_arthropods", "Eklembacaklı Belası"),
            Map.entry("knockback", "Geri Tepme"), Map.entry("fire_aspect", "Ateş Yönü"),
            Map.entry("looting", "Yağma"), Map.entry("sweeping_edge", "Süpürme Kenarı"),
            Map.entry("efficiency", "Verimlilik"), Map.entry("silk_touch", "İpek Dokunuş"),
            Map.entry("unbreaking", "Kırılmazlık"), Map.entry("fortune", "Servet"),
            Map.entry("power", "Güç"), Map.entry("punch", "Yumruk"), Map.entry("flame", "Alev"),
            Map.entry("infinity", "Sonsuzluk"), Map.entry("luck_of_the_sea", "Denizin Şansı"),
            Map.entry("lure", "Yem"), Map.entry("loyalty", "Sadakat"), Map.entry("impaling", "Delip Geçme"),
            Map.entry("riptide", "Girdap"), Map.entry("channeling", "Yönlendirme"),
            Map.entry("multishot", "Çoklu Atış"), Map.entry("quick_charge", "Hızlı Dolum"),
            Map.entry("piercing", "Delme"), Map.entry("mending", "Onarım"),
            Map.entry("vanishing_curse", "Yok Olma Laneti"), Map.entry("swift_sneak", "Hızlı Sinsilik"),
            Map.entry("soul_speed", "Ruh Hızı"), Map.entry("density", "Yoğunluk"),
            Map.entry("breach", "Gedik"), Map.entry("wind_burst", "Rüzgar Patlaması"),
            Map.entry("lunge", "Hamle"));

    static String enchant(String key) {
        String t = EN.get(key);
        if (t != null) return t;
        StringBuilder sb = new StringBuilder();
        for (String p : key.split("_")) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
        }
        return sb.toString();
    }

    static String roman(int n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
    }
}
