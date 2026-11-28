package net.yedili.guard;

/** Tek bir ceza kaydı (ban, ipban, mute, ipmute, warn, ipwarn, kick). */
final class Punishment {
    static final String BAN = "ban", IPBAN = "ipban", MUTE = "mute", IPMUTE = "ipmute",
            WARN = "warn", IPWARN = "ipwarn", KICK = "kick";

    long id;
    String type;
    String name;      // oyuncu adı (IP'ye ceza ise IP)
    String uuid;
    String ip;
    String actor;     // cezayı veren (YediliNetworkGuard / yetkili adı / Konsol)
    String reason;
    String category;  // Guard için: Reklam / Küfür / ...
    String channel;   // chat / pm
    String server;
    String detail;    // Guard: yazılan ifade (siteye KONMAZ)
    long created;
    long expires;     // 0 = kalıcı
    boolean active = true;
    String removedBy;
    long removedAt;

    boolean permanent() {
        return expires == 0;
    }

    boolean live(long now) {
        return active && (expires == 0 || expires > now);
    }

    boolean isIpType() {
        return type.equals(IPBAN) || type.equals(IPMUTE) || type.equals(IPWARN);
    }

    boolean isBan() {
        return type.equals(BAN) || type.equals(IPBAN);
    }

    boolean isMute() {
        return type.equals(MUTE) || type.equals(IPMUTE);
    }

    boolean isWarn() {
        return type.equals(WARN) || type.equals(IPWARN);
    }
}
