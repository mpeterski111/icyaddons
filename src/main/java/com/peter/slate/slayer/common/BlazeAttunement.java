package com.peter.slate.slayer.common;

import java.util.Locale;
import java.util.regex.Pattern;

/** Noamm's dagger families and Hellion Shield modes; see third-party/Noamm-BlazeDaggers.txt. */
public enum BlazeAttunement {
    ASHEN(0, 0xAAAAAA), SPIRIT(1, 0xFFFFFF), AURIC(0, 0xFFFF55), CRYSTAL(1, 0x55FFFF),
    IMMUNE(-1, 0xFF5555);

    private static final Pattern WORD = Pattern.compile("\\b(ASHEN|SPIRIT|AURIC|CRYSTAL)\\b");
    private static final Pattern CLOCK = Pattern.compile(
        "^(ASHEN|SPIRIT|AURIC|CRYSTAL|IMMUNE)(?:\\s+♨\\s*\\d+)?(?:\\s+\\d{1,2}:\\d{2})?$");
    private static final Pattern FORMATTING = Pattern.compile("§.");
    public final int family, color;

    BlazeAttunement(int family, int color) { this.family = family; this.color = color; }

    public static String plain(String text) {
        return text == null ? "" : FORMATTING.matcher(text).replaceAll("").strip().toUpperCase(Locale.ROOT);
    }

    public static BlazeAttunement fromText(String text) {
        var match = WORD.matcher(plain(text));
        if (!match.find()) return null;
        var result = valueOf(match.group(1));
        return match.find() ? null : result;
    }

    public static BlazeAttunement clock(String text) {
        var match = CLOCK.matcher(plain(text));
        return match.matches() ? valueOf(match.group(1)) : null;
    }

    public static int family(String id) {
        return switch (id) {
            case "STARRED_HEARTFIRE_DAGGER", "HEARTFIRE_DAGGER", "BURSTFIRE_DAGGER", "FIREDUST_DAGGER" -> 0;
            case "STARRED_HEARTMAW_DAGGER", "HEARTMAW_DAGGER", "BURSTMAW_DAGGER", "MAWDUST_DAGGER" -> 1;
            default -> -1;
        };
    }

    public BlazeAttunement other() {
        return switch (this) {
            case ASHEN -> AURIC;
            case AURIC -> ASHEN;
            case SPIRIT -> CRYSTAL;
            case CRYSTAL -> SPIRIT;
            case IMMUNE -> IMMUNE;
        };
    }
}
