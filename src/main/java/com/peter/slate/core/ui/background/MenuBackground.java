package com.peter.slate.core.ui.background;

import com.mojang.blaze3d.platform.NativeImage;
import com.peter.slate.core.ui.settings.GuiStyleConfig;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Owns one animated texture for one open settings screen. */
public final class MenuBackground implements AutoCloseable {
    private static final ExecutorService LOADERS = Executors.newVirtualThreadPerTaskExecutor();
    private static final AtomicInteger IDS = new AtomicInteger();
    private final Identifier textureId = Identifier.parse("slate:menu_background/" + IDS.incrementAndGet());
    private final Consumer<String> status;
    private String requested = "";
    private Future<GifAnimation> loading;
    private GifAnimation animation;
    private DynamicTexture texture;
    private int uploadedFrame = -1;
    private long started;

    public MenuBackground(Consumer<String> status) { this.status = status; }

    /** Called only while a settings menu is rendering. */
    public void render(GuiGraphicsExtractor graphics, float x, float y, float width, float height) {
        GuiStyleConfig style = GuiStyleConfig.get();
        if (!style.backgroundEnabled) { close(); return; }
        String file = style.backgroundFile == null ? "" : style.backgroundFile.strip();
        if (!file.equals(requested)) {
            close();
            requested = file;
            if (!file.isEmpty()) {
                loading = LOADERS.submit(() -> {
                    Path path = Path.of(file);
                    if (!path.isAbsolute()) path = FabricLoader.getInstance().getConfigDir().resolve(path);
                    return GifAnimation.read(path);
                });
            }
        }
        if (loading != null && loading.isDone()) {
            try {
                animation = loading.get();
                started = System.nanoTime();
            } catch (Exception error) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                status.accept("could not load the menu GIF: " + cause.getMessage());
            }
            loading = null;
        }
        if (animation == null) return;
        int frame = animation.frameAt((System.nanoTime() - started) / 1_000_000);
        if (frame != uploadedFrame) {
            if (texture == null) {
                NativeImage image = new NativeImage(animation.width(), animation.height(), false);
                image.getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(animation.pixels(frame));
                texture = new DynamicTexture(() -> "icyaddons menu background", image);
                Minecraft.getInstance().getTextureManager().register(textureId, texture);
            } else {
                texture.getPixels().getPixelBytes().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(animation.pixels(frame));
                texture.upload();
            }
            uploadedFrame = frame;
        }
        float scale = Math.max((float)width / animation.width(), (float)height / animation.height());
        int drawWidth = Math.round(animation.width() * scale), drawHeight = Math.round(animation.height() * scale);
        int opacity = Math.round(fraction(style.backgroundOpacity, 0.85F) * 255);
        graphics.enableScissor((int)Math.ceil(x), (int)Math.ceil(y), (int)Math.floor(x + width), (int)Math.floor(y + height));
        graphics.blit(RenderPipelines.GUI_TEXTURED, textureId, Math.round(x + (width - drawWidth) / 2), Math.round(y + (height - drawHeight) / 2),
            0, 0, drawWidth, drawHeight, 1, 1, 1, 1, opacity << 24 | 0xFFFFFF);
        graphics.disableScissor();
        graphics.fill((int)Math.ceil(x), (int)Math.ceil(y), (int)Math.floor(x + width), (int)Math.floor(y + height),
            Math.round(fraction(style.backgroundDim, 0.4F) * 255) << 24 | 0x050A10);
    }

    private static float fraction(float value, float fallback) {
        return Float.isFinite(value) ? Math.max(0, Math.min(1, value)) : fallback;
    }

    @Override public void close() {
        if (loading != null) loading.cancel(true);
        if (texture != null) Minecraft.getInstance().getTextureManager().release(textureId);
        loading = null;
        texture = null;
        animation = null;
        uploadedFrame = -1;
        requested = "";
    }
}
