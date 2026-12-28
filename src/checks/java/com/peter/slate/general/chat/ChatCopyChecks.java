package com.peter.slate.general.chat;

public final class ChatCopyChecks {
    public static void main(String[] args) {
        check(ChatCopy.gesture(1, true), "shift right-click copies");
        check(!ChatCopy.gesture(0, true), "shift left-click retains normal chat behavior");
        check(!ChatCopy.gesture(1, false) && !ChatCopy.gesture(2, true), "other gestures do not copy");
        check(row(20, 255, 1, 0, 20) == 0, "bottom visible message");
        check(row(20, 245, 1, 7, 20) == 8, "scrolled second line selects its parent");
        check(row(20, 255, .5, 0, 20) == 1, "chat scale changes hit testing");
        check(row(20, 255, 2, 0, 20) == 0, "large chat scale");
        check(row(20, 280, 1, 0, 20) == -1, "input field is not a message");
        check(row(20, 100, 1, 0, 20) == -1, "above visible messages");
        check(row(500, 255, 1, 0, 20) == -1, "outside chat width");
        check(row(20, 245, 1, 19, 20) == -1, "past final message");
        check(row(20, 255, 1, 0, 0) == -1, "empty history");
        check(row(20, 255, 0, 0, 20) == -1 && row(20, 255, Double.NaN, 0, 20) == -1, "invalid scale");
        check(row(Double.NaN, 255, 1, 0, 20) == -1, "invalid pointer");
        System.out.println("Shift right-click chat copying, scaled coordinates and scroll boundaries passed.");
    }
    private static int row(double x, double y, double scale, int scroll, int count) {
        return ChatCopy.lineIndex(x, y, 300, scale, 320, 9, 10, scroll, count);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
