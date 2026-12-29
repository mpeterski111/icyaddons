package com.peter.slate.core.branding;

/** Display identity. The saved-config and Fabric namespaces remain stable. */
public final class ClientBrand {
    public static final String NAME = "icyaddons";
    public static final int LIGHT_BLUE = 0xB9F1FF;
    public static final int MIDDLE_BLUE = 0x66BAFF;
    public static final int DEEP_BLUE = 0x4785ED;

    public static int colorAt(float progress) {
        float point = Math.max(0, Math.min(1, progress));
        int from = point <= 0.53F ? LIGHT_BLUE : MIDDLE_BLUE;
        int to = point <= 0.53F ? MIDDLE_BLUE : DEEP_BLUE;
        float blend = point <= 0.53F ? point / 0.53F : (point - 0.53F) / 0.47F;
        int red = Math.round((from >> 16 & 255) * (1 - blend) + (to >> 16 & 255) * blend);
        int green = Math.round((from >> 8 & 255) * (1 - blend) + (to >> 8 & 255) * blend);
        int blue = Math.round((from & 255) * (1 - blend) + (to & 255) * blend);
        return red << 16 | green << 8 | blue;
    }

    private ClientBrand() { }
}
