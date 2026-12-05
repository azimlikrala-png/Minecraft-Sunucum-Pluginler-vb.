package net.yedili.box;

import java.util.Locale;

/** Rutbe tablosu: 15 rutbe x 5 kademe (I-V). Puan = savas puani + para/150. */
final class Rutbe {
    static long[] START = {0, 1000, 3000, 6000, 10000, 15000, 22000, 30000, 40000, 55000, 75000, 100000, 130000, 170000, 220000, 300000};
    static String[] NAME = {
        "&7🌱 Acemi", "&c🥉 Bronze", "&8🌑 Kömür", "&6🟠 Bakır", "&7⛓️ Demir", "&e🟡 Altın", "&b💎 Platinium", "&3🔷 Elmas",
        "&4🔴 Redstone", "&2🟩 Zümrüt", "&9⚔️ Usta", "&6👑 Kral", "&d🔮 Efsane", "&5✨ Efsanevi", "&4⚡ Ölümsüz"};
    static int tiers = 5;

    static String roman(int n) {
        String[] t = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return t[Math.max(1, Math.min(n, t.length)) - 1];
    }

    /** config.yml "rutbe.rutbeler" bolumunden tabloyu yukler (bozuksa varsayilan kalir). */
    static void load(org.bukkit.configuration.file.FileConfiguration c) {
        tiers = Math.max(1, Math.min(10, c.getInt("rutbe.kademe-sayisi", 5)));
        org.bukkit.configuration.ConfigurationSection s = c.getConfigurationSection("rutbe.rutbeler");
        if (s == null) return;
        java.util.List<long[]> pts = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (String k : s.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection e = s.getConfigurationSection(k);
            if (e == null || e.getString("isim") == null) continue;
            names.add(e.getString("isim"));
            pts.add(new long[]{Math.max(0, e.getLong("puan"))});
        }
        if (names.isEmpty()) return;
        // puana gore sirala
        Integer[] ord = new Integer[names.size()];
        for (int i = 0; i < ord.length; i++) ord[i] = i;
        java.util.Arrays.sort(ord, (x, y) -> Long.compare(pts.get(x)[0], pts.get(y)[0]));
        String[] nn = new String[ord.length];
        long[] st = new long[ord.length + 1];
        for (int i = 0; i < ord.length; i++) { nn[i] = names.get(ord[i]); st[i] = pts.get(ord[i])[0]; }
        st[0] = 0;
        long max = c.getLong("rutbe.maksimum-puan", 300000);
        st[ord.length] = Math.max(max, st[ord.length - 1] + 1);
        NAME = nn;
        START = st;
    }

    /** name: renkli rutbe adi (kademeli), next: sonraki kademenin puani, left: kalan puan. */
    record Info(String name, long next, long left, boolean max) { }

    static Info of(long puan) {
        if (puan < 0) puan = 0;
        if (puan >= START[START.length - 1] || NAME.length == 0) return new Info(NAME[NAME.length - 1] + " " + roman(tiers), 0, 0, true);
        int i = 0;
        while (puan >= START[i + 1]) i++;
        long bas = START[i], bit = START[i + 1];
        long aralik = Math.max(1, (bit - bas) / tiers);
        int tier = (int) Math.min(tiers, (puan - bas) / aralik + 1);
        long next = bas + tier * aralik;
        return new Info(NAME[i] + " " + roman(tier), next, next - puan, false);
    }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace("̇", "").replace('ı', 'i').replace('ş', 's')
                .replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('ç', 'c').trim();
    }

    /** "Kömur", "kömür", "komur" -> indeks; bulunamazsa -1. */
    static int find(String arg) {
        String a = norm(arg);
        for (int i = 0; i < NAME.length; i++) {
            String n = NAME[i];
            n = n.substring(n.lastIndexOf(' ') + 1);
            if (norm(n).equals(a)) return i;
        }
        return -1;
    }

    static String names() {
        StringBuilder sb = new StringBuilder();
        for (String n : NAME) { if (sb.length() > 0) sb.append(", "); sb.append(n.substring(n.lastIndexOf(' ') + 1)); }
        return sb.toString();
    }
}
