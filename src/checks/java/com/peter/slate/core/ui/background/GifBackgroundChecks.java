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
        System.out.println("GIF composition, disposal, timing, color and cancellation checks passed.");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
