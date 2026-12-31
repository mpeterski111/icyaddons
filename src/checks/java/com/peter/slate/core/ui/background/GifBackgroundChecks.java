package com.peter.slate.core.ui.background;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.metadata.IIOMetadataNode;

public final class GifBackgroundChecks {
    public static void main(String[] args) throws Exception {
        var file = Files.createTempFile("icy-gif-check-", ".gif");
        try {
            var writer = ImageIO.getImageWritersByFormatName("gif").next();
            try (var output = ImageIO.createImageOutputStream(file.toFile())) {
                writer.setOutput(output); writer.prepareWriteSequence(null);
                for (int i = 0; i < 3; i++) {
                    var frame = new BufferedImage(i == 0 ? 3 : 1, i == 0 ? 2 : 1, BufferedImage.TYPE_INT_RGB);
                    for (int y = 0; y < frame.getHeight(); y++) for (int x = 0; x < frame.getWidth(); x++)
                        frame.setRGB(x, y, i == 0 ? 0xFF0000 : i == 1 ? 0x0000FF : 0x00FF00);
                    var metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(frame), null);
                    var tree = (IIOMetadataNode)metadata.getAsTree("javax_imageio_gif_image_1.0");
                    var control = (IIOMetadataNode)tree.getElementsByTagName("GraphicControlExtension").item(0);
                    control.setAttribute("delayTime", Integer.toString((i + 1) * 5));
                    control.setAttribute("disposalMethod", i == 1 ? "restoreToPrevious" : "doNotDispose");
                    control.setAttribute("transparentColorFlag", "FALSE");
                    var descriptor = (IIOMetadataNode)tree.getElementsByTagName("ImageDescriptor").item(0);
                    descriptor.setAttribute("imageLeftPosition", Integer.toString(i));
                    descriptor.setAttribute("imageTopPosition", i == 2 ? "1" : "0");
                    metadata.setFromTree("javax_imageio_gif_image_1.0", tree);
                    writer.writeToSequence(new IIOImage(frame, null, metadata), null);
                }
                writer.endWriteSequence();
            } finally { writer.dispose(); }
            var animation = GifAnimation.read(file);
            check(animation.frameCount() == 3 && animation.width() == 3 && animation.height() == 2, "logical canvas and all frames retained");
            check(animation.durationMillis() == 300, "frame-specific GIF timing retained");
            check(animation.frameAt(49) == 0 && animation.frameAt(50) == 1 && animation.frameAt(150) == 2
                && animation.frameAt(300) == 0 && animation.frameAt(-1) == 0, "frame boundaries and looping");
            check(animation.pixels(0)[0] == 0xFF0000FF, "RGBA upload stores red in the correct channel");
            check(animation.pixels(1)[1] == 0xFFFF0000 && animation.pixels(1)[0] == 0xFF0000FF, "delta frames composite at their offsets");
            check(animation.pixels(2)[1] == 0xFF0000FF && animation.pixels(2)[5] == 0xFF00FF00, "restore-to-previous disposal removes the prior patch");
            cache(file, animation);
            Thread.currentThread().interrupt();
            try { GifAnimation.read(file); throw new AssertionError("cancelled GIF load continued"); }
            catch (InterruptedIOException expected) { }
            finally { Thread.interrupted(); }
            Files.writeString(file, "invalid GIF");
            try { GifAnimation.read(file); throw new AssertionError("invalid GIF accepted"); }
            catch (IOException expected) { }
        } finally { Files.deleteIfExists(file); }
        if (args.length == 1) {
            var animation = GifAnimation.read(java.nio.file.Path.of(args[0]));
            System.out.println("Local GIF: " + animation.frameCount() + " frames, " + animation.width() + "x" + animation.height() + ", " + animation.durationMillis() + " ms");
        }
        System.out.println("GIF composition, disposal, timing, color, preload reuse, reload and cancellation checks passed.");
    }

    private static void cache(java.nio.file.Path file, GifAnimation animation) throws Exception {
        int[] reads = {0};
        var cache = new GifCache(Runnable::run, path -> { reads[0]++; return GifAnimation.read(path); });
        var preloaded = cache.request(file);
        check(preloaded.isDone() && preloaded.get().frameCount() == 3, "preload completes before menu open");
        for (int open = 0; open < 5; open++) {
            var reopened = cache.request(file.getParent().resolve(".").resolve(file.getFileName()));
            check(reopened == preloaded && reopened.get() == preloaded.get(), "reopening immediately reuses decoded frames");
        }
        check(reads[0] == 1, "repeated opens perform no GIF reads");
        cache.clear();
        check(cache.request(file) != preloaded && reads[0] == 2, "explicit reload decodes the same path again");

        var tasks = new java.util.ArrayList<Runnable>();
        var asynchronous = new GifCache(tasks::add, path -> { reads[0]++; return animation; });
        var stale = asynchronous.request(file);
        var current = asynchronous.request(file.resolveSibling("replacement.gif"));
        check(stale.isCancelled() && !current.isDone(), "file changes cancel the pending old decode");
        tasks.get(0).run();
        check(reads[0] == 2, "a cancelled preload cannot decode or overwrite the replacement");
        tasks.get(1).run();
        check(current.isDone() && current.get() == animation, "the replacement is available on its first open");
        var queued = asynchronous.request(file);
        asynchronous.clear();
        tasks.get(2).run();
        check(queued.isCancelled() && reads[0] == 3, "disabling cancels queued work");

        var failing = new GifCache(Runnable::run, path -> { throw new IOException("missing"); });
        var failure = failing.request(file);
        try { failure.get(); throw new AssertionError("load failure was lost"); }
        catch (java.util.concurrent.ExecutionException expected) { check(expected.getCause() instanceof IOException, "failure preserved for the menu"); }
        check(failing.request(file) == failure, "failed files are not retried every frame");
        failing.clear();
        check(failing.request(file) != failure, "reload permits recovery after a load error");
        cache.clear(); asynchronous.clear(); failing.clear();
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
