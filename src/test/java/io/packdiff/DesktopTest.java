package io.packdiff;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class DesktopTest {
    @TempDir Path root;

    @Test void backgroundExportIsExactAndRefusesOverwrite() throws Exception {
        var sample = Demo.sample();
        Path expected = root.resolve("expected.json"), actual = root.resolve("actual.json");
        Reports.save(sample, true, expected);
        for (int i = 0; i < 2; i++) {
            var done = new java.util.concurrent.CompletableFuture<Throwable>();
            SwingUtilities.invokeAndWait(() -> Desktop.saveAsync(sample, true, actual, e -> {
                if (SwingUtilities.isEventDispatchThread()) done.complete(e);
                else done.completeExceptionally(new AssertionError("off EDT"));
            }));
            Throwable failure = done.get(10, java.util.concurrent.TimeUnit.SECONDS);
            if (i == 0) assertNull(failure);
            else assertInstanceOf(FileAlreadyExistsException.class, failure);
            assertEquals(-1, Files.mismatch(expected, actual));
        }
    }

    @Test void staleLargeFiltersCannotReplaceNewResults() throws Exception {
        var panel = new AtomicReference<ResultsPanel>();
        var sample = Demo.sample();
        var many = new Comparison(java.util.Collections.nCopies(2000, sample.changes().getFirst()), List.of());
        SwingUtilities.invokeAndWait(() -> {
            Theme.install();
            panel.set(new ResultsPanel());
            panel.get().showResult(many);
            var field = find(panel.get(), JTextField.class);
            field.setText("missing");
            field.setText("map_atlas");
        });
        var count = new java.util.concurrent.atomic.AtomicInteger();
        for (int i = 0; i < 200 && count.get() != 2000; i++) {
            Thread.sleep(20);
            SwingUtilities.invokeAndWait(() -> count.set(find(panel.get(), JTable.class).getRowCount()));
        }
        assertEquals(2000, count.get());
        SwingUtilities.invokeAndWait(() -> {
            panel.get().showResult(many);
            panel.get().showResult(sample);
        });
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(() -> assertEquals(8, find(panel.get(), JTable.class).getRowCount()));
    }

    @Test void sampleFiltersAndReset() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Theme.install();
            Desktop app = new Desktop();
            button(app, "Try sample").doClick(0);
            JTable table = find(app, JTable.class);
            assertEquals(8, table.getRowCount());
            button(app, "Added").doClick(0);
            assertEquals(2, table.getRowCount());
            JTextField field = find(app, JTextField.class);
            field.setText("null");
            assertEquals(0, table.getRowCount());
            field.setText("sha256");
            assertEquals(0, table.getRowCount());
            field.setText("map_atlas");
            assertEquals(1, table.getRowCount());
            field.setText("");
            button(app, "Changes").doClick(0);
            find(find(app, ResultsPanel.class), JComboBox.class).setSelectedIndex(2);
            assertEquals(1, table.getRowCount());
            table.setRowSelectionInterval(0, 0);
            assertTrue(button(app, "View details").isEnabled());
            button(app, "Exit sample").doClick(0);
            assertFalse(button(app, "Export report").isEnabled());
        });
    }

    @Test void folderDropsRunARealBackgroundComparison() throws Exception {
        var a = Files.createDirectories(root.resolve("A/mods"));
        var b = Files.createDirectories(root.resolve("B/mods"));
        Files.createDirectories(b.resolve("config"));
        ScannerTest.jar(b.resolve("x.jar"), "fabric.mod.json",
                "{\"id\":\"abc\",\"version\":\"2\",\"name\":\"<html><b>sample</b>\"}");
        AtomicReference<Desktop> instance = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            Theme.install();
            Desktop app = new Desktop();
            instance.set(app);
            var targets = children(app).filter(c -> c instanceof JPanel p && p.getTransferHandler() != null)
                    .map(JPanel.class::cast).toList();
            assertEquals(2, targets.size());
            drop(targets.get(0), a);
            drop(targets.get(1), b);
            find(app, JComboBox.class).setSelectedItem(PackScanner.Scope.MODS);
            button(app, "Compare").doClick(0);
        });
        var done = new java.util.concurrent.CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            var timer = new Timer(30, null);
            timer.addActionListener(e -> {
                if (button(instance.get(), "Export report").isEnabled() || done.getCount() == 0) {
                    timer.stop();
                    done.countDown();
                }
            });
            timer.start();
        });
        try {
            assertTrue(done.await(10, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            done.countDown();
        }
        SwingUtilities.invokeAndWait(() -> {
            JTable table = find(instance.get(), JTable.class);
            assertEquals(1, table.getRowCount());
            assertEquals("Added", table.getValueAt(0, 0));
            var label = (JLabel) table.prepareRenderer(table.getCellRenderer(0, 2), 0, 2);
            assertNull(label.getClientProperty("html"));
            assertTrue(label.getText().startsWith("<html>"));
        });
    }

    private static void drop(JPanel target, Path path) {
        var data = new Transferable() {
            public DataFlavor[] getTransferDataFlavors() { return new DataFlavor[]{DataFlavor.javaFileListFlavor}; }
            public boolean isDataFlavorSupported(DataFlavor f) { return f.equals(DataFlavor.javaFileListFlavor); }
            public Object getTransferData(DataFlavor f) { return List.of(path.toFile()); }
        };
        assertTrue(target.getTransferHandler().importData(new TransferHandler.TransferSupport(target, data)));
    }

    private static Stream<Component> children(Component c) {
        return c instanceof Container container
                ? Stream.concat(Stream.of(c), Stream.of(container.getComponents()).flatMap(DesktopTest::children))
                : Stream.of(c);
    }

    private static <T> T find(Component parent, Class<T> type) {
        return children(parent).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static JButton button(Component parent, String name) {
        return children(parent).filter(c -> c instanceof JButton b && b.getText() != null && b.getText().startsWith(name))
                .map(JButton.class::cast).findFirst().orElseThrow();
    }
}
