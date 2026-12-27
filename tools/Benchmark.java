package io.packdiff;

import java.awt.*;
import java.awt.event.MouseEvent;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import static io.packdiff.Comparison.*;

/** Single-machine probe. Run with a 512 MiB heap against either build's installed libraries. */
public final class Benchmark {
    private static ResultsPanel panel;
    private static JTable grid;
    private static JTextField search;
    private static long time(Runnable task) throws Exception {
        long[] elapsed = {0};
        SwingUtilities.invokeAndWait(() -> {
            long start = System.nanoTime();
            task.run();
            elapsed[0] = System.nanoTime() - start;
        });
        return elapsed[0] / 1000;
    }
    private static <T> T find(Container root, Class<T> t) {
        for (Component c : root.getComponents()) {
            if (t.isInstance(c)) return t.cast(c);
            if (c instanceof Container child) {
                T value = find(child, t);
                if (value != null) return value;
            }
        }
        return null;
    }
    private static void waitFor(java.util.function.BooleanSupplier done) throws Exception {
        boolean[] ok = {false};
        for (int i=0;i<1200;i++) {
            SwingUtilities.invokeAndWait(() -> ok[0] = done.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(10);
        }
        throw new AssertionError("timeout");
    }
    public static void main(String[] args) throws Exception {
        List<Change> rows = new ArrayList<>();
        Random rng = new Random(15);
        for (int i=0;i<60000;i++) {
            String id = "test_" + i;
            var item = new Item(Kind.MOD,id,"Mod " + rng.nextInt(99999999),"1.0","Fabric",
                    "mods/" + "fixture-".repeat(9) + id + ".jar","f".repeat(64));
            rows.add(i < 30000 ? new Change(Status.REMOVED,item,null) : new Change(Status.ADDED,null,item));
        }
        var result = new Comparison(rows,List.of());
        time(() -> {
            Theme.install();
            panel = new ResultsPanel();
            grid = find(panel,JTable.class);
            search = find(panel,JTextField.class);
            panel.showResult(result);
        });
        waitFor(() -> grid.getRowCount()==60000);
        long start=System.nanoTime();
        long sort=time(() -> {
            if (grid.getRowSorter()!=null) grid.getRowSorter().toggleSortOrder(2);
            else {
                var header=grid.getTableHeader();
                var evt=new MouseEvent(header,MouseEvent.MOUSE_CLICKED,1,0,header.getHeaderRect(2).x+2,4,1,false,MouseEvent.BUTTON1);
                for(var l:header.getMouseListeners()) l.mouseClicked(evt);
            }
        });
        String first=rows.stream().map(Change::name).min(String.CASE_INSENSITIVE_ORDER).orElseThrow();
        waitFor(() -> grid.getRowCount()==60000 && first.equals(grid.getValueAt(0,2)));
        System.out.printf("sort EDT %d us, wall %d ms%n",sort,(System.nanoTime()-start)/1000000);
        System.out.println("retained sort EDT us "+time(()->panel.showResult(new Comparison(rows,List.of()))));
        for (char c:"test_".toCharArray()) {
            System.out.println("edit EDT us "+time(()->search.replaceSelection(String.valueOf(c))));
            Thread.sleep(220);
        }
        Path output=Path.of(args[0]);
        start=System.nanoTime();
        long save=time(()-> {
            try {
                try {
                    var launch=Desktop.class.getDeclaredMethod("saveAsync",Comparison.class,boolean.class,Path.class,java.util.function.Consumer.class);
                    launch.invoke(null,result,true,output,(java.util.function.Consumer<Throwable>) e->{if(e!=null)throw new AssertionError(e);});
                } catch (NoSuchMethodException old) { Reports.save(result,true,output); }
            } catch(Exception e){throw new AssertionError(e);}
        });
        waitFor(()-> {
            try(var f=new java.io.RandomAccessFile(output.toFile(),"r")){
                f.seek(Math.max(0,f.length()-2));
                return f.read()==125 && f.read()==10;
            }catch(Exception e){return false;}
        });
        System.out.printf("save EDT %d us, wall %d ms, bytes %d%n",save,(System.nanoTime()-start)/1000000,Files.size(output));
        for(String q:List.of("null","sha256"))
            System.out.println(q+" hits "+Demo.sample().changes().stream().filter(c->c.status()!=Status.UNCHANGED&&c.searchText().contains(q)).count());
    }
}
