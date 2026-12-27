package io.packdiff;

import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;

import static io.packdiff.Theme.*;

final class Desktop extends JPanel {
    private final Folder before = new Folder("BEFORE");
    private final Folder after = new Folder("AFTER");
    private final JButton compare = button("Compare", this::compare);
    private final JButton swap = button("⇄", this::swap);
    private final JComboBox<PackScanner.Scope> scope = new JComboBox<>(PackScanner.Scope.values());
    private final JLabel scopeLabel = label("Scope", 13, MUTED, false);
    private final JButton demo = button("Try sample", this::demo);
    private final JButton export = button("Export report", this::export);
    private final ResultsPanel results = new ResultsPanel();
    private final JPanel center = panel(new BorderLayout());
    private final JLabel progress = label("", 14, MUTED, false);
    private Comparison current;
    private final Consumer<SwingWorker<Comparison, String>> submit;
    private final Scan scan;
    private ScanWorker worker;
    private boolean sample;
    private boolean exporting;

    @FunctionalInterface
    interface Scan {
        Comparison run(Path left, Path right, PackScanner.Scope scope, Consumer<String> progress,
                       Consumer<PackScanner.Scope> selected) throws Exception;
    }

    static void open() {
        install();
        var frame = new JFrame("PackDiff");
        frame.setIconImages(List.of(logo(16), logo(32), logo(64), logo(128)));
        var app = new Desktop();
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.setContentPane(app);
        frame.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                if (!app.canClose()) {
                    Toolkit.getDefaultToolkit().beep();
                    app.export.setText("Saving… Please wait");
                    return;
                }
                if (app.worker != null) app.worker.stopScan();
                app.results.cancelPending();
                frame.dispose();
            }
        });
        frame.setMinimumSize(new Dimension(1000, 630));
        var bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setSize(Math.min(1160, bounds.width), Math.min(820, bounds.height));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    Desktop() {
        this(SwingWorker::execute, PackScanner::compare);
    }

    Desktop(Consumer<SwingWorker<Comparison, String>> submit, Scan scan) {
        super(new BorderLayout(0, 22));
        this.submit = submit;
        this.scan = scan;
        setBackground(BASE);
        setBorder(pad(24, 28, 24, 28));
        var top = panel(new BorderLayout(0, 24));
        var brand = panel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        brand.add(new JLabel(new ImageIcon(logo(40))));
        brand.add(label("  PackDiff", 25, TEXT, true));
        brand.add(label("      Minecraft modpack comparison", 14, MUTED, false));
        var actions = panel(new FlowLayout(FlowLayout.RIGHT, 8, 1));
        scopeLabel.setLabelFor(scope);
        scope.getAccessibleContext().setAccessibleName("Comparison scope");
        scope.addActionListener(e -> reset());
        actions.add(scopeLabel);
        actions.add(scope);
        actions.add(demo);
        actions.add(export);
        var header = panel(new BorderLayout());
        header.add(brand);
        header.add(actions, BorderLayout.EAST);
        top.add(header, BorderLayout.NORTH);

        var selectors = panel(new GridLayout(1, 2, 12, 0));
        selectors.add(before);
        selectors.add(after);
        var row = panel(new BorderLayout(12, 0));
        row.add(selectors);
        var tools = panel(new FlowLayout(FlowLayout.RIGHT, 6, 18));
        swap.setFont(swap.getFont().deriveFont(17f));
        swap.setToolTipText("Swap before and after");
        swap.getAccessibleContext().setAccessibleName("Swap folders");
        tools.add(swap);
        accent(compare, true);
        tools.add(compare);
        row.add(tools, BorderLayout.EAST);
        top.add(row);
        add(top, BorderLayout.NORTH);
        add(center);
        reset();
    }

    private void display(Component content) {
        center.removeAll();
        center.add(content);
        center.revalidate();
        center.repaint();
    }

    private void reset() {
        results.cancelPending();
        scope.setEnabled(true);
        scopeLabel.setText("Scope");
        current = null;
        sample = false;
        before.update();
        after.update();
        demo.setText("Try sample");
        export.setEnabled(false);
        compare.setEnabled(before.path != null && after.path != null);
        swap.setEnabled(before.path != null || after.path != null);
        display(ResultsPanel.message("Choose two folders to compare",
                "Drop a modpack or mods folder into each slot, or try the built-in sample."));
    }

    private void swap() {
        Path old = before.path;
        before.path = after.path;
        after.path = old;
        reset();
    }

    void demo() {
        if (sample) {
            reset();
            return;
        }
        sample = true;
        scope.setEnabled(false);
        before.name.setText("Meadow  1.4   ·   Sample");
        after.name.setText("Meadow  1.5   ·   Sample");
        demo.setText("Exit sample");
        compare.setEnabled(false);
        swap.setEnabled(false);
        present(Demo.sample());
    }

    private void present(Comparison result) {
        current = result;
        results.showResult(result);
        display(results);
        export.setEnabled(!exporting);
    }

    private void compare() {
        if (worker != null) {
            worker.stopScan();
            return;
        }
        reset();
        scope.setEnabled(false);
        before.browse.setEnabled(false);
        after.browse.setEnabled(false);
        demo.setEnabled(false);
        swap.setEnabled(false);
        compare.setText("Cancel");
        progress.setText("Preparing comparison…");
        var busy = panel(new BorderLayout(0, 12));
        var bar = new JProgressBar();
        bar.setIndeterminate(true);
        busy.add(bar, BorderLayout.NORTH);
        busy.add(progress, BorderLayout.CENTER);
        var holder = panel(new BorderLayout());
        holder.add(busy, BorderLayout.NORTH);
        display(holder);
        worker = new ScanWorker(bar);
        submit.accept(worker);
    }

    private final class ScanWorker extends SwingWorker<Comparison, String> {
        private final Path left = before.path;
        private final Path right = after.path;
        private final PackScanner.Scope requested = (PackScanner.Scope) scope.getSelectedItem();
        private final JProgressBar bar;
        private PackScanner.Scope selected;

        ScanWorker(JProgressBar bar) { this.bar = bar; }

        @Override protected Comparison doInBackground() throws Exception {
            return scan.run(left, right, requested, this::publish, s -> selected = s);
        }

        @Override protected void process(List<String> paths) {
            if (worker == this) progress.setText(paths.getLast());
        }

        // EDT only. A queued worker may never enter doInBackground or deliver done.
        // Detach first, even if the task has finished and its completion is queued.
        void stopScan() {
            if (detach()) cancel(true);
        }

        private boolean detach() {
            if (worker != this) return false;
            worker = null;
            bar.setIndeterminate(false);
            before.browse.setEnabled(true);
            after.browse.setEnabled(true);
            demo.setEnabled(true);
            compare.setText("Compare");
            reset();
            return true;
        }

        @Override protected void done() {
            if (!detach() || isCancelled()) return;
            try {
                present(get());
                if (requested == PackScanner.Scope.AUTO) scopeLabel.setText(selected.toString());
            } catch (ExecutionException e) {
                error(e.getCause());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void export() {
        var chooser = new JFileChooser();
        chooser.setDialogTitle("Export full report");
        chooser.setAcceptAllFileFilterUsed(false);
        var markdown = new FileNameExtensionFilter("Markdown changelog (*.md)", "md");
        var json = new FileNameExtensionFilter("JSON with hashes (*.json)", "json");
        chooser.addChoosableFileFilter(markdown);
        chooser.addChoosableFileFilter(json);
        chooser.setFileFilter(markdown);
        chooser.setSelectedFile(new File(sample ? "packdiff-sample" : "packdiff"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        boolean asJson = chooser.getFileFilter() == json;
        String ext = asJson ? ".json" : ".md";
        Path file = chooser.getSelectedFile().toPath();
        if (!file.toString().toLowerCase(java.util.Locale.ROOT).endsWith(ext)) file = Path.of(file + ext);
        Path destination = file;
        exportTo(destination, asJson, failure -> {
            if (failure != null) error(failure);
            else JOptionPane.showMessageDialog(this, "Saved " + destination.getFileName(),
                    "Report exported", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    boolean canClose() { return !exporting; }

    void exportTo(Path destination, boolean asJson, Consumer<Throwable> finish) {
        exporting = true;
        export.setEnabled(false);
        export.setText("Saving…");
        saveAsync(current, asJson, destination, failure -> {
            exporting = false;
            export.setText("Export report");
            export.setEnabled(current != null);
            finish.accept(failure);
        });
    }

    static void saveAsync(Comparison snapshot, boolean json, Path file, Consumer<Throwable> finish) {
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                Reports.save(snapshot, json, file);
                return null;
            }
            @Override protected void done() {
                try {
                    get();
                    finish.accept(null);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    finish.accept(e);
                } catch (ExecutionException e) {
                    finish.accept(e.getCause());
                }
            }
        }.execute();
    }

    private void error(Throwable e) {
        var text = new JTextArea(Main.message(e));
        text.setEditable(false);
        text.setOpaque(false);
        JOptionPane.showMessageDialog(this, text, "PackDiff", JOptionPane.ERROR_MESSAGE);
    }

    private final class Folder extends JPanel {
        final JLabel name = label("", 15, TEXT, true);
        final JButton browse = button("Browse", this::choose);
        Path path;

        Folder(String title) {
            super(new BorderLayout(10, 0));
            setBackground(PANEL);
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
                    pad(12, 16, 12, 12)));
            var text = panel(new GridLayout(2, 1, 0, 2));
            text.add(label(title, 12, MINT, true));
            text.add(name);
            add(text);
            browse.getAccessibleContext().setAccessibleName("Browse " + title.toLowerCase(java.util.Locale.ROOT));
            add(browse, BorderLayout.EAST);
            setTransferHandler(new TransferHandler() {
                @Override public boolean canImport(TransferSupport input) {
                    return worker == null && input.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
                }
                @Override public boolean importData(TransferSupport input) {
                    if (!canImport(input)) return false;
                    try {
                        var files = (List<?>) input.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                        if (files.size() != 1 || !(files.getFirst() instanceof File file) || !file.isDirectory())
                            return false;
                        path = file.toPath();
                        reset();
                        return true;
                    } catch (Exception e) {
                        error(e);
                        return false;
                    }
                }
            });
        }

        void update() {
            String display = path == null ? "Drop a folder here" : path.toString();
            if (display.length() > 42) display = "…" + display.substring(display.length() - 41);
            name.setText(display);
            name.setToolTipText(path == null ? null : "Folder  ·  " + path);
        }

        void choose() {
            var chooser = new JFileChooser(path == null ? null : path.toFile());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setDialogTitle("Choose a pack or mods folder");
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                path = chooser.getSelectedFile().toPath();
                reset();
            }
        }
    }
}
