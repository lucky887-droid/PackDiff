package io.packdiff;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Render the real sample view and application icon without opening windows. */
public final class Preview {
    public static void main(String[] args) throws Exception {
        Path output = Files.createDirectories(Path.of(args[0]));
        SwingUtilities.invokeAndWait(() -> {
            Theme.install();
            var app = new Desktop();
            app.demo();
            app.setSize(1160, 792);
            layout(app);
            var image = new BufferedImage(app.getWidth(), app.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            app.printAll(g);
            g.dispose();
            try {
                ImageIO.write(image, "PNG", output.resolve("sample.png").toFile());
                var png = new ByteArrayOutputStream();
                ImageIO.write(Theme.logo(256), "PNG", png);
                var ico = ByteBuffer.allocate(22 + png.size()).order(ByteOrder.LITTLE_ENDIAN);
                ico.putShort((short)0).putShort((short)1).putShort((short)1).putInt(0)
                        .putShort((short)1).putShort((short)32).putInt(png.size()).putInt(22).put(png.toByteArray());
                Files.write(output.resolve("packdiff.ico"), ico.array());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private static void layout(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) if (child instanceof Container nested) layout(nested);
    }
}
