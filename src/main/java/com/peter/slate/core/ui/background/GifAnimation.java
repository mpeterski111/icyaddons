package com.peter.slate.core.ui.background;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import org.w3c.dom.Node;

/** Decodes a bounded, composited GIF once, away from the render thread. */
public final class GifAnimation {
    private static final long MAX_BYTES = 16L * 1024 * 1024;
    private static final long MAX_PIXELS = 1920L * 1080;
    private static final long MAX_DECODED_BYTES = 48L * 1024 * 1024;
    private final int width, height;
    private final List<int[]> frames;
    private final long[] ends;

    private GifAnimation(int width, int height, List<int[]> frames, long[] ends) {
        this.width = width;
        this.height = height;
        this.frames = List.copyOf(frames);
        this.ends = ends;
    }

    public int width() { return width; }
    public int height() { return height; }
    public int frameCount() { return frames.size(); }
    public long durationMillis() { return ends[ends.length - 1]; }
    /** Packed ABGR, ready for a little-endian RGBA texture upload. */
    public int[] pixels(int index) { return frames.get(index); }

    public int frameAt(long elapsedMillis) {
        long time = Math.max(0, elapsedMillis) % durationMillis();
        int low = 0, high = ends.length - 1;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (time < ends[middle]) high = middle;
            else low = middle + 1;
        }
        return low;
    }

    public static GifAnimation read(Path path) throws IOException {
        long size = Files.size(path);
        if (size < 1 || size > MAX_BYTES) throw new IOException("GIF must be smaller than 16 MiB");
        ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
        try (var input = ImageIO.createImageInputStream(path.toFile())) {
            reader.setInput(input, false, false);
            Node stream = reader.getStreamMetadata().getAsTree("javax_imageio_gif_stream_1.0");
            Node logical = child(stream, "LogicalScreenDescriptor");
            int sourceWidth = number(logical, "logicalScreenWidth", 0);
            int sourceHeight = number(logical, "logicalScreenHeight", 0);
            validateSize(sourceWidth, sourceHeight);
            int count = reader.getNumImages(true);
            if (count < 1 || count > 240) throw new IOException("GIF must contain between 1 and 240 frames");
            double scale = Math.min(1, Math.min(640.0 / sourceWidth, 360.0 / sourceHeight));
            int width = Math.max(1, (int)Math.round(sourceWidth * scale));
            int height = Math.max(1, (int)Math.round(sourceHeight * scale));
            if ((long)width * height * count * 4 > MAX_DECODED_BYTES)
                throw new IOException("GIF needs too much memory; shorten it or reduce its resolution");
            var canvas = new BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB);
            var scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            BufferedImage restore = null;
            var frames = new ArrayList<int[]>(count);
            long[] ends = new long[count];
            String previousDisposal = "none";
            int previousX = 0, previousY = 0, previousW = 0, previousH = 0;
            int background = backgroundColor(stream);
            for (int index = 0; index < count; index++) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("GIF loading cancelled");
                Graphics2D graphics = canvas.createGraphics();
                try {
                    if (previousDisposal.equals("restoreToBackgroundColor")) {
                        graphics.setComposite(AlphaComposite.Src);
                        graphics.setColor(new Color(background, true));
                        graphics.fillRect(previousX, previousY, previousW, previousH);
                    } else if (previousDisposal.equals("restoreToPrevious") && restore != null) {
                        graphics.setComposite(AlphaComposite.Src);
                        graphics.drawImage(restore, 0, 0, null);
                    }
                    Node metadata = reader.getImageMetadata(index).getAsTree("javax_imageio_gif_image_1.0");
                    Node descriptor = child(metadata, "ImageDescriptor");
                    Node control = child(metadata, "GraphicControlExtension");
                    int x = number(descriptor, "imageLeftPosition", 0), y = number(descriptor, "imageTopPosition", 0);
                    int w = number(descriptor, "imageWidth", sourceWidth), h = number(descriptor, "imageHeight", sourceHeight);
                    validateSize(w, h);
                    if (x < 0 || y < 0 || x + w > sourceWidth || y + h > sourceHeight)
                        throw new IOException("GIF frame exceeds the canvas");
                    String disposal = attribute(control, "disposalMethod", "none");
                    if (disposal.equals("restoreToPrevious")) {
                        if (restore == null) restore = new BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D copy = restore.createGraphics();
                        try { copy.setComposite(AlphaComposite.Src); copy.drawImage(canvas, 0, 0, null); }
                        finally { copy.dispose(); }
                    }
                    graphics.setComposite(AlphaComposite.SrcOver);
                    BufferedImage frame = reader.read(index);
                    graphics.drawImage(frame, x, y, null);
                    frame.flush();
                    previousDisposal = disposal;
                    previousX = x; previousY = y; previousW = w; previousH = h;
                    background = attribute(control, "transparentColorFlag", "FALSE").equalsIgnoreCase("TRUE") ? 0 : backgroundColor(stream);
                    int delay = number(control, "delayTime", 10) * 10;
                    ends[index] = (index == 0 ? 0 : ends[index - 1]) + Math.max(20, delay == 0 ? 100 : delay);
                } finally { graphics.dispose(); }
                Graphics2D resize = scaled.createGraphics();
                try {
                    resize.setComposite(AlphaComposite.Src);
                    resize.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    resize.drawImage(canvas, 0, 0, width, height, null);
                } finally { resize.dispose(); }
                int[] pixels = scaled.getRGB(0, 0, width, height, null, 0, width);
                for (int pixel = 0; pixel < pixels.length; pixel++) {
                    int color = pixels[pixel];
                    pixels[pixel] = color & 0xFF00FF00 | (color >>> 16 & 0xFF) | (color & 0xFF) << 16;
                }
                frames.add(pixels);
            }
            return new GifAnimation(width, height, frames, ends);
        } finally { reader.dispose(); }
    }

    private static void validateSize(int width, int height) throws IOException {
        if (width < 1 || height < 1 || (long)width * height > MAX_PIXELS)
            throw new IOException("GIF canvas must be no larger than 1920 x 1080");
    }

    private static int backgroundColor(Node stream) {
        Node table = child(stream, "GlobalColorTable");
        int selected = number(table, "backgroundColorIndex", -1);
        if (table != null) for (Node color = table.getFirstChild(); color != null; color = color.getNextSibling()) {
            if (number(color, "index", -2) == selected)
                return 0xFF000000 | number(color, "red", 0) << 16 | number(color, "green", 0) << 8 | number(color, "blue", 0);
        }
        return 0;
    }

    private static Node child(Node node, String name) {
        if (node != null) for (Node next = node.getFirstChild(); next != null; next = next.getNextSibling())
            if (next.getNodeName().equals(name)) return next;
        return null;
    }
    private static String attribute(Node node, String name, String fallback) {
        Node value = node == null || node.getAttributes() == null ? null : node.getAttributes().getNamedItem(name);
        return value == null ? fallback : value.getNodeValue();
    }
    private static int number(Node node, String name, int fallback) {
        try { return Integer.parseInt(attribute(node, name, Integer.toString(fallback))); }
        catch (NumberFormatException ignored) { return fallback; }
    }
}
