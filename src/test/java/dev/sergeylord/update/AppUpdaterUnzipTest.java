package dev.sergeylord.update;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppUpdaterUnzipTest {

    @TempDir
    Path tmp;

    @Test
    void findsExeInsideNestedZipFolder() throws Exception {
        Path zip = tmp.resolve("app.zip");
        try (OutputStream out = Files.newOutputStream(zip);
             ZipOutputStream zos = new ZipOutputStream(out)) {
            zos.putNextEntry(new ZipEntry("ArbitrParser/"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("ArbitrParser/ArbitrParser.exe"));
            zos.write("fake".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        Path extracted = tmp.resolve("out");
        AppUpdater.unzip(zip, extracted);
        Path root = AppUpdater.findAppRoot(extracted).orElseThrow();
        assertTrue(Files.isRegularFile(root.resolve("ArbitrParser.exe")));
        assertEquals("ArbitrParser", root.getFileName().toString());
    }
}
