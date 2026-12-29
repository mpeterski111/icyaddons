package com.peter.slate.general.chat;

import com.peter.slate.core.branding.ClientBrand;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;

public final class ChatMessages {
    public static final int BRAND_COLOR = 0x55AAFF;
    public static final int BRACKET_COLOR = 0xFF85C0;
    private ChatMessages() { }

    public static MutableComponent prefix() {
        String tag = "[" + ClientBrand.NAME + "]";
        MutableComponent result = Component.empty();
        for (int index = 0; index < tag.length(); index++)
            result.append(Component.literal(tag.substring(index, index + 1))
                .withColor(ClientBrand.colorAt((float)index / (tag.length() - 1))));
        return result.append(Component.literal(" ").withColor(0xFFFFFF));
    }

    /** Keeps legacy message colors while giving the brand its own explicit style. */
    public static MutableComponent format(String message) {
        MutableComponent result = Component.empty();
        Style style = Style.EMPTY;
        int index = 0;
        while (index < message.length()) {
            if (message.charAt(index) == '§' && index + 1 < message.length()) {
                ChatFormatting code = ChatFormatting.getByCode(message.charAt(index + 1));
                if (code != null) style = style.applyLegacyFormat(code);
                index += 2;
            } else if (message.startsWith("[slate]", index) || message.startsWith("[" + ClientBrand.NAME + "]", index)) {
                result.append(prefix());
                index += message.startsWith("[slate]", index) ? 7 : ClientBrand.NAME.length() + 2;
                if (index < message.length() && message.charAt(index) == ' ') index++;
            } else {
                result.append(Component.literal(String.valueOf(message.charAt(index++))).setStyle(style));
            }
        }
        return result;
    }

    public static MutableComponent grey(String message) {
        String plain = message.replaceAll("(?i)§[0-9a-fk-or]", "");
        boolean legacy = plain.startsWith("[slate]");
        boolean branded = legacy || plain.startsWith("[" + ClientBrand.NAME + "]");
        if (branded) plain = plain.substring(legacy ? 7 : ClientBrand.NAME.length() + 2).stripLeading();
        MutableComponent body = Component.literal(plain)
            .withStyle(style -> style.withColor(TextColor.fromRgb(0xD3D3D3)));
        return branded ? prefix().append(body) : body;
    }
}
