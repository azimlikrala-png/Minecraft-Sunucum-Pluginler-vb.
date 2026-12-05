package net.yedili.box;

import java.util.Locale;

/** Rutbe tablosu: 15 rutbe x 5 kademe (I-V). Puan = savas puani + para/150. */
final class Rutbe {
    static final long[] START = {0, 1000, 3000, 6000, 10000, 15000, 22000, 30000, 40000, 55000, 75000, 100000, 130000, 170000, 220000, 300000};
    static final String[] NAME = {
        "&7🌱 Acemi", "&c🥉 Bronze", "&8🌑 Kömür", "&6🟠 Bakır", "&7⛓️ Demir", "&e🟡 Altın", "&b💎 Platinium", "&3🔷 Elmas",
        "&4🔴 Redstone", "&2🟩 Zümrüt", "&9⚔️ Usta", "&6👑 Kral", "&d🔮 Efsane", "&5✨ Efsanevi", "&4⚡ Ölümsüz"};
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** name: renkli rutbe adi (kademeli), next: sonraki kademenin puani, left: kalan puan. */
    record Info(String name, long next, long left, boolean max) { }

    static Info of(long puan) {
        if (puan < 0) puan = 0;
        if (puan >= START[START.length - 1]) return new Info("&4⚡ Ölümsüz V", 0, 0, true);
        int i = 0;
        while (puan >= START[i + 1]) i++;
        long bas = START[i], bit = START[i + 1];
        long aralik = Math.max(1, (bit - bas) / 5);
        int tier = (int) Math.min(5, (puan - bas) / aralik + 1);
        long next = bas + tier * aralik;
        return new Info(NAME[i] + " " + ROMAN[tier - 1], next, next - puan, false);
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
