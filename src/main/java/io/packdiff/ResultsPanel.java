package io.packdiff;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;

import static io.packdiff.Comparison.*;
import static io.packdiff.Theme.*;

final class ResultsPanel extends JPanel {
    private final Grid model = new Grid();
    private final JTable table = new JTable(model);
    private final JTextField search = new JTextField(16);
    private final JComboBox<String> kind = new JComboBox<>(new String[]{"All types", "Mods", "Configs", "Scripts"});
    private final List<JButton> filters = new ArrayList<>();
    private final JLabel footer = label("", 13, MUTED, false);
    private final JButton details = button("View details", this::detail);
    private final JButton warnings = button("", this::warnings);
    private final CardLayout cards = new CardLayout();
    private final JPanel body = panel(cards);
    private Comparison result;
    private int filter;

    ResultsPanel() {
        super(new BorderLayout(0, 13));
        setOpaque(false);
        var toolbar = panel(new BorderLayout(10, 0));
        var tabs = panel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        for (int i = 0; i < 5; i++) {
            int index = i;
            var tab = button("", () -> { filter = index; refresh(); });
            tab.setMargin(new Insets(7, 9, 7, 9));
            filters.add(tab);
            tabs.add(tab);
        }
        toolbar.add(tabs);
        var controls = panel(new BorderLayout(8, 0));
        search.putClientProperty("JTextField.placeholderText", "Search name, ID, file…");
        search.getAccessibleContext().setAccessibleName("Search results");
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refresh(); }
            public void removeUpdate(DocumentEvent e) { refresh(); }
            public void changedUpdate(DocumentEvent e) { refresh(); }
        });
        kind.getAccessibleContext().setAccessibleName("Filter by type");
        kind.addActionListener(e -> refresh());
        controls.add(search);
        controls.add(kind, BorderLayout.EAST);
        toolbar.add(controls, BorderLayout.EAST);
        add(toolbar, BorderLayout.NORTH);

        table.setDefaultRenderer(Object.class, new Cell());
        table.setRowHeight(46);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setShowHorizontalLines(true);
        table.setGridColor(LINE);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setPreferredSize(new Dimension(10, 40));
        table.getTableHeader().setReorderingAllowed(false);
        int[] widths = {145, 100, 350, 180, 180};
        for (int i = 0; i < widths.length; i++)
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.getSelectionModel().addListSelectionListener(e -> details.setEnabled(table.getSelectedRow() >= 0));
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.rowAtPoint(e.getPoint()) >= 0) detail();
            }
        });
        table.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "inspect");
        table.getActionMap().put("inspect", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { detail(); }
        });
        var scroll = new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        body.add(scroll, "rows");
        body.add(message("No matching items", "Try another filter or clear your search."), "empty");
        body.add(message("No differences found", "Select Unchanged to browse matching items."), "same");
        add(body);
        var bottom = panel(new BorderLayout());
        bottom.add(footer);
        var actions = panel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        warnings.setForeground(GOLD);
        actions.add(warnings);
        actions.add(details);
        bottom.add(actions, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);
    }

    static JPanel message(String title, String caption) {
        var box = panel(new GridBagLayout());
        box.setOpaque(true);
        box.setBackground(PANEL);
        box.setBorder(BorderFactory.createLineBorder(LINE));
        var text = panel(new GridLayout(2, 1, 0, 6));
        for (var label : List.of(label(title, 21, TEXT, true), label(caption, 14, MUTED, false))) {
            label.setHorizontalAlignment(SwingConstants.CENTER);
            text.add(label);
        }
        box.add(text);
        return box;
    }

    void showResult(Comparison comparison) {
        result = comparison;
        filter = 0;
        search.setText("");
        kind.setSelectedIndex(0);
        warnings.setVisible(!result.warnings().isEmpty());
        warnings.setText("Warnings  " + result.warnings().size());
        refresh();
    }

    private static int category(Status s) {
        return switch (s) {
            case ADDED -> 1;
            case REMOVED -> 2;
            case UNCHANGED -> 4;
            default -> 3;
        };
    }

    private void refresh() {
        if (result == null) return;
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        int type = kind.getSelectedIndex();
        List<Change> visible = new ArrayList<>();
        int[] counts = new int[5];
        for (var change : result.changes()) {
            if (type != 0 && type != change.kind().ordinal() + 1) continue;
            if (!query.isEmpty() && !change.searchText().contains(query)) continue;
            int group = category(change.status());
            counts[group]++;
            if (group != 4) counts[0]++;
            if (filter == group || (filter == 0 && group != 4)) visible.add(change);
        }
        String[] names = {"Changes", "Added", "Removed", "Modified", "Unchanged"};
        for (int i = 0; i < filters.size(); i++) {
            var tab = filters.get(i);
            tab.setText(names[i] + "  " + counts[i]);
            accent(tab, filter == i);
        }
        model.rows = visible;
        model.fireTableDataChanged();
        cards.show(body, !visible.isEmpty() ? "rows" : filter == 0 && result.differences() == 0 ? "same" : "empty");
        details.setEnabled(false);
        footer.setText(visible.size() + " shown    /    " + result.changes().size()
                + " total     ·     Exports include all differences");
    }

    private void warnings() {
        showText("Scan warnings", String.join("\n\n", result.warnings()));
    }

    private void detail() {
        if (table.getSelectedRow() < 0) return;
        var c = model.rows.get(table.convertRowIndexToModel(table.getSelectedRow()));
        showText("Change details", Reports.title(c.status()) + "   /   " + c.name() + "\n\nBEFORE\n" +
                description(c.before()) + "\n\nAFTER\n" + description(c.after()));
    }

    private String description(Item item) {
        if (item == null) return "Absent";
        return item.file() + (item.kind() == Kind.MOD ? "\n" + item.loader() + "   " + item.id() + "   "
                + item.version() : "") + "\nSHA-256\n" + item.sha256();
    }

    private void showText(String title, String content) {
        var area = new JTextArea(content, 17, 68);
        area.setLineWrap(true);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setEditable(false);
        area.setCaretPosition(0);
        area.setBorder(pad(12, 12, 12, 12));
        JOptionPane.showMessageDialog(this, new JScrollPane(area), title, JOptionPane.PLAIN_MESSAGE);
    }

    private static final class Grid extends AbstractTableModel {
        List<Change> rows = List.of();
        private final String[] columns = {"  Status", "  Type", "  Item", "  Before", "  After"};
        @Override public int getColumnCount() { return columns.length; }
        @Override public String getColumnName(int column) { return columns[column]; }
        @Override public int getRowCount() { return rows.size(); }
        @Override public Object getValueAt(int row, int col) {
            var c = rows.get(row);
            return switch (col) {
                case 0 -> Reports.title(c.status());
                case 1 -> Reports.title(c.kind());
                case 2 -> c.name();
                case 3 -> value(c.before(), c.status());
                default -> value(c.after(), c.status());
            };
        }
        private String value(Item item, Status status) {
            if (item == null) return "—";
            if (status == Status.RENAMED) return item.file().substring("mods/".length());
            if (!item.version().isEmpty()) return item.version();
            return item.sha256().substring(0, 10);
        }
    }

    private final class Cell extends DefaultTableCellRenderer {
        Cell() { putClientProperty("html.disable", true); }
        @Override public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                                  boolean focused, int row, int col) {
            super.getTableCellRendererComponent(t, value, selected, focused, row, col);
            var status = model.rows.get(t.convertRowIndexToModel(row)).status();
            setForeground(col == 0 ? color(status) : col == 2 ? TEXT : MUTED);
            setBorder(pad(0, 12, 0, 6));
            setFont(t.getFont().deriveFont(col == 0 || col == 2 ? Font.BOLD : Font.PLAIN, 14f));
            return this;
        }
    }
}
