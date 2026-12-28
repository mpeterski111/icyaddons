package com.peter.slate.general.chat;

/** Chat coordinates are in GUI pixels; chat scale is applied separately by the renderer. */
public final class ChatCopy {
    private ChatCopy() { }
    public static boolean gesture(int button, boolean shift) { return button == 1 && shift; }
    public static int lineIndex(double mouseX, double mouseY, int guiHeight, double scale,
                                int chatWidth, int lineHeight, int linesPerPage, int scroll, int lineCount) {
        if (!Double.isFinite(scale) || scale <= 0 || !Double.isFinite(mouseX) || !Double.isFinite(mouseY)
            || lineHeight <= 0 || linesPerPage <= 0 || scroll < 0) return -1;
        double x = mouseX / scale - 4, y = mouseY / scale;
        double bottom = Math.floor((guiHeight - 40) / scale);
        if (x < -4 || x > chatWidth / scale + 8 || y >= bottom || y <= bottom - linesPerPage * lineHeight) return -1;
        int index = scroll + (int) Math.floor((bottom - y) / lineHeight);
        return index >= 0 && index < lineCount ? index : -1;
    }
}
