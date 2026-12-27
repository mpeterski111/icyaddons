package com.peter.slate.dungeons.invincibility;

public final class InvincibilityChecks {
    public static void main(String[] args) {
        var centered = InvincibilityLayout.bounds(800, 450, 40, 10, 3, -1, -1, true);
        check(centered.x() == 340 && centered.y() == 210, "proc title remains centered until moved");
        var moved = InvincibilityLayout.bounds(800, 450, 100, 48, 2, 760, 440, false);
        check(moved.x() == 600 && moved.y() == 354, "resized timers stay within the screen");
        var tiny = InvincibilityLayout.bounds(40, 20, 100, 48, 8, 999, 999, false);
        check(tiny.width() <= 40 && tiny.height() <= 20 && tiny.scale() < 1, "small windows fit the same rendered scale");
        check(InvincibilityLayout.bounds(800, 450, 10, 10, Float.NaN, 0, 0, false).scale() == 1, "invalid scale repaired");
        for (String[] order : new String[][]{
            {"SPIRIT", "BONZO", "PHOENIX"}, {"SPIRIT", "PHOENIX", "BONZO"},
            {"BONZO", "SPIRIT", "PHOENIX"}, {"BONZO", "PHOENIX", "SPIRIT"},
            {"PHOENIX", "SPIRIT", "BONZO"}, {"PHOENIX", "BONZO", "SPIRIT"}
        }) {
            var sequence = new InvincibilityProcSequence();
            for (int index = 0; index < order.length; index++) {
                check(sequence.proc(order[index]) == index + 1, "activation order, not mask identity, determines the count");
            }
            sequence.ready(order[0]);
            check(sequence.proc(order[1]) == 1, "a used source becoming ready resets the chain");
            check(sequence.proc(order[1]) == 1, "a repeated source starts a new cycle");
            sequence.reset();
            check(sequence.proc(order[2]) == 1, "disconnect/run resets clear the count");
        }
        var sequence = new InvincibilityProcSequence();
        sequence.proc("SPIRIT");
        sequence.ready("PHOENIX");
        check(sequence.proc("BONZO") == 2, "an unused source becoming ready does not reset active masks");
        System.out.println("All mask/pet activation orders, cooldown and reset checks passed.");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
