package io.packdiff;

import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static io.packdiff.Comparison.Status.*;
import static org.junit.jupiter.api.Assertions.*;
import static io.packdiff.ScannerTest.jar;

class MetadataTest {
    @TempDir Path root;
    Path a,b;
    @BeforeEach void prepare() throws IOException {
        a=Files.createDirectories(root.resolve("a/mods"));
        b=Files.createDirectories(root.resolve("b/mods"));
    }
    Comparison compare() throws IOException { return PackScanner.compare(a,b,x->{}); }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"id\":[\"alpha\"],\"version\":\"1\"",
        "\"id\":\"alpha\",\"version\":42",
        "\"id\":\"alpha\",\"version\":\"\"",
        "\"id\":\"a\",\"version\":\"1\"",
        "\"id\":\"alpha\",\"id\":\"beta\",\"version\":\"2\"",
        "\"id\":\"alpha\",\"version\":\"1\",\"version\":\"2\"",
        "\"id\":\"Alpha\",\"version\":\"1\"",
        "\"id\":\"alpha.beta\",\"version\":\"1\""
    })
    void invalidIdentityUsesFilename(String fields) throws IOException {
        jar(a.resolve("bad.jar"),"fabric.mod.json","{"+fields+"}");
        var result=compare();
        assertEquals("", result.changes().getFirst().before().id());
        assertTrue(result.warnings().getFirst().contains("mods/bad.jar"));
    }

    @Test void quiltDuplicateWrapperAndValidHyphen() throws IOException {
        String inner="{\"id\":\"good-id\",\"version\":\"1\",\"metadata\":{\"id\":\"ignore\"}}";
        jar(a.resolve("one.jar"),"quilt.mod.json","{\"quilt_loader\":"+inner+"}");
        jar(b.resolve("two.jar"),"quilt.mod.json","{\"quilt_loader\":"+inner+",\"quilt_loader\":"+inner+"}");
        var result=compare();
        assertEquals(1,result.warnings().size());
        assertEquals("good-id",result.changes().getLast().before().id());
    }

    static void forge(Path root,String version,String properties) throws IOException {
        jar(root.resolve("one.jar"),"META-INF/mods.toml",
            "[[mods]]\nmodId='example'\nversion='"+version+"'\n[properties]\n"+properties);
    }

    @Test void localPropertiesChangeAndRepack() throws IOException {
        String placeholder="${file.release}";
        forge(a,placeholder,"release='4.5.0'");
        forge(b,placeholder,"release='4.5.1'");
        assertEquals(1,compare().count(UPDATED));
        forge(b,placeholder,"release='4.5.0'");
        assertEquals(1,compare().count(UNCHANGED));
        forge(b,placeholder,"release='4.5.${file.patch}'\npatch=0");
        assertEquals(1,compare().count(REPACKED));
        assertEquals("4.5.0",compare().changes().getFirst().after().version());
    }

    @ParameterizedTest
    @ValueSource(strings={"${file.missing}","${file.jarVersion}","${file.loop}","${global.mcVersion}","${file.huge}","${file.array}"})
    void unknownVersionIsNeverRepackedOrUpdated(String ref) throws IOException {
        forge(a,ref,"loop='${file.loop}'\nhuge='"+"a".repeat(300)+"'\narray=[1]");
        forge(b,"1.0","");
        assertEquals(1,compare().count(CHANGED));
        assertTrue(compare().warnings().getFirst().contains("unknown version"));
        forge(b,ref,"");
        assertEquals(1,compare().count(CHANGED));
    }

    @Test void escapedVersionIsLiteralEvenIfPropertyChangesOrIsMissing() throws IOException {
        String escaped = "1.0-$${file.release}";
        forge(a, escaped, "release='0'");
        forge(b, escaped, "release='1'");
        var result = compare();
        assertEquals(1, result.count(REPACKED));
        assertEquals("1.0-${file.release}", result.changes().getFirst().before().version());
        assertEquals("1.0-${file.release}", result.changes().getFirst().after().version());
        forge(b, escaped, "");
        assertEquals(1, compare().count(REPACKED));
        assertTrue(compare().warnings().isEmpty());
    }

    @Test void mixedAndNestedEscapesDoNotReenterResolution() throws IOException {
        String pattern = "${file.base}-$${file.patch}-${file.patch}";
        String props = "base='1.$${file.literal}.${file.minor}'\nminor=2\npatch=";
        forge(a, pattern, props + "4");
        forge(b, pattern, props + "5");
        var result = compare();
        assertEquals(1, result.count(UPDATED));
        assertEquals("1.${file.literal}.2-${file.patch}-4",result.changes().getFirst().before().version());
        assertEquals("1.${file.literal}.2-${file.patch}-5",result.changes().getFirst().after().version());
    }

    @Test void substitutionLimitIsSharedAcrossTheVersion() throws IOException {
        String placeholder = "${file.a}";
        forge(a, placeholder.repeat(16), "a=1");
        forge(b, placeholder.repeat(17), "a=1");
        var result = compare();
        assertEquals("1".repeat(16),result.changes().getFirst().before().version());
        assertEquals("",result.changes().getFirst().after().version());
        assertEquals(1,result.count(CHANGED));
        assertEquals(1,result.warnings().size());
    }

    @ParameterizedTest
    @ValueSource(strings={"${file.x:-1}", "${file.${file.key}}", "1-${file.a", "1-$${file.a"})
    void unsupportedSyntaxWarns(String ref) throws IOException {
        forge(a,ref,"a=1\nkey='a'");
        var result = compare();
        assertEquals("",result.changes().getFirst().before().version());
        assertTrue(result.warnings().getFirst().contains("unknown version"));
    }

    @Test void physicalInventoryIsLoaderSpecific() throws IOException {
        String id="[[mods]]\nmodId='example.tool'\nversion='1'";
        jar(a.resolve(".neo.JAR"),"META-INF/neoforge.mods.toml",id);
        jar(a.resolve("forge.jar"),"META-INF/mods.toml",id);
        jar(a.resolve(".dot.jar"),"fabric.mod.json","{\"id\":\"mod-a\",\"version\":\"1\"}");
        jar(a.resolve("case.JAR"),"fabric.mod.json","{\"id\":\"mod-b\",\"version\":\"1\"}");
        var result=compare();
        assertEquals(4,result.count(REMOVED));
        assertEquals(2,result.warnings().stream().filter(w->w.contains("Fabric Loader")).count());
        assertEquals(1,result.warnings().stream().filter(w->w.contains("forge.jar")).count());
        assertTrue(result.changes().stream().anyMatch(c->c.before().id().equals("example.tool")));
    }

    @Test @EnabledOnOs(OS.WINDOWS) void windowsHidden() throws IOException {
        var path=a.resolve("hidden.jar");
        jar(path,"fabric.mod.json","{\"id\":\"hidden\",\"version\":\"1\"}");
        Files.setAttribute(path,"dos:hidden",true);
        assertEquals(1,compare().count(REMOVED));
        assertTrue(compare().warnings().getFirst().contains("Fabric Loader"));
    }
}
