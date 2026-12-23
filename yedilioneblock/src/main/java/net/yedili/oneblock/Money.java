package net.yedili.oneblock;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Para bicimleme ve okuma: 1K, 2.5M, 1B, 3T. */
final class Money {
    private Money() {}

    static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static String trim(double d) {
        BigDecimal b = BigDecimal.valueOf(d).setScale(2, RoundingMode.DOWN).stripTrailingZeros();
        return b.toPlainString();
    }

    static String fmt(double v) {
        boolean neg = v < 0;
        double a = Math.abs(v);
        String s;
        if (a >= 1e12) s = trim(a / 1e12) + "T";
        else if (a >= 1e9) s = trim(a / 1e9) + "B";
        else if (a >= 1e6) s = trim(a / 1e6) + "M";
        else if (a >= 1e3) s = trim(a / 1e3) + "K";
        else s = trim(a);
        return neg ? "-" + s : s;
    }

    /** 1.234.567,89 gibi tam gosterim. */
    static String full(double v) {
        return String.format(java.util.Locale.US, "%,.2f", v);
    }

    static double parse(String in) throws NumberFormatException {
        String s = in.trim().toLowerCase().replace(',', '.');
        if (s.isEmpty()) throw new NumberFormatException();
        double mult = 1;
        char last = s.charAt(s.length() - 1);
        switch (last) {
            case 'k' -> mult = 1e3;
            case 'm' -> mult = 1e6;
            case 'b' -> mult = 1e9;
            case 't' -> mult = 1e12;
            default -> { }
        }
        if (mult != 1) s = s.substring(0, s.length() - 1);
        double v = Double.parseDouble(s) * mult;
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new NumberFormatException();
        return round(v);
    }
}
