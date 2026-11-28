package net.yedili.guard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mesaj, yazı tipi ve süre yardımcıları. */
final class Msg {
    private Msg() {}

    static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final String SC_MAP = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Pattern DUR = Pattern.compile("(\\d+)(mo|y|w|d|h|m|s)");
    private static final Pattern DUR_FULL = Pattern.compile("(\\d+(mo|y|w|d|h|m|s))+");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    /** Statik yazıları small caps yapar. &x renk kodlarına dokunmaz. Placeholder ({x}) içine uygulama! */
    static String sc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length()) {
                b.append(c).append(s.charAt(++i));
                continue;
            }
            char l = Character.toLowerCase(c);
            switch (l) {
                case 'ç' -> l = 'c';
                case 'ğ' -> l = 'g';
                case 'ı' -> l = 'i';
                case 'ö' -> l = 'o';
                case 'ş' -> l = 's';
                case 'ü' -> l = 'u';
                default -> { }
            }
            if (l >= 'a' && l <= 'z') b.append(SC_MAP.charAt(l - 'a'));
            else b.append(c);
        }
        return b.toString();
    }

    static Component c(String legacy) {
        return LEGACY.deserialize(legacy);
    }

    /** "3m30s", "1d", "2w", "1mo", "1y" -> true */
    static boolean isDuration(String s) {
        return DUR_FULL.matcher(s.toLowerCase(Locale.ROOT)).matches();
    }

    /** "1d12h" -> milisaniye */
    static long parseDur(String s) {
        long ms = 0;
        Matcher m = DUR.matcher(s.toLowerCase(Locale.ROOT).replace(" ", ""));
        while (m.find()) {
            long n = Long.parseLong(m.group(1));
            switch (m.group(2)) {
                case "y" -> ms += n * 365L * 86_400_000L;
                case "mo" -> ms += n * 30L * 86_400_000L;
                case "w" -> ms += n * 7L * 86_400_000L;
                case "d" -> ms += n * 86_400_000L;
                case "h" -> ms += n * 3_600_000L;
                case "m" -> ms += n * 60_000L;
                default -> ms += n * 1_000L;
            }
        }
        return ms;
    }

    /** 1 gün 2 sa 3 dk gibi okunabilir süre (en fazla 3 parça) */
    static String fmt(long ms) {
        long sec = Math.max(1, (ms + 999) / 1000);
        long d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60, s = sec % 60;
        List<String> parts = new ArrayList<>();
        if (d > 0) parts.add(d + " gün");
        if (h > 0) parts.add(h + " sa");
        if (m > 0) parts.add(m + " dk");
        if (s > 0 && d == 0 && h == 0) parts.add(s + " sn");
        if (parts.size() > 3) parts = parts.subList(0, 3);
        return String.join(" ", parts);
    }

    static String date(long ms, ZoneId zone) {
        return DATE.format(Instant.ofEpochMilli(ms).atZone(zone));
    }
}
