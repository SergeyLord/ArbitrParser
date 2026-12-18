package dev.sergeylord.update;

import dev.sergeylord.Main;
import dev.sergeylord.config.AppDefaults;
import dev.sergeylord.config.AppVersion;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Проверка / скачивание релиза с GitHub и запуск внешнего updater.bat
 * (подмена файлов после выхода из {@code ArbitrParser.exe}).
 */
public final class AppUpdater {

    public record CheckResult(
            String currentVersion,
            GitHubRelease latest,
            boolean updateAvailable,
            Optional<Path> installDir
    ) {
    }

    private final GitHubReleaseClient client;

    public AppUpdater() {
        this(new GitHubReleaseClient());
    }

    public AppUpdater(GitHubReleaseClient client) {
        this.client = client;
    }

    public CheckResult check() throws IOException, InterruptedException {
        String current = AppVersion.current();
        GitHubRelease latest = client.fetchLatest();
        boolean newer = VersionComparator.isNewer(latest.tagName(), current);
        return new CheckResult(current, latest, newer, findInstallDir());
    }

    /**
     * Скачать zip, распаковать, написать updater.bat и запустить его.
     * Вызывающий код должен сразу закрыть приложение.
     */
    public void downloadAndLaunchUpdater(GitHubRelease release, Consumer<String> status)
            throws IOException, InterruptedException {
        Path installDir = findInstallDir().orElseThrow(() -> new IOException(
                "Обновление работает только из установленного ArbitrParser.exe "
                        + "(не из gradlew run)."
        ));
        if (status != null) {
            status.accept("Скачиваю " + release.zipName() + "…");
        }
        Path work = Files.createTempDirectory("arbitr-update-");
        Path zip = work.resolve(release.zipName());
        client.download(release.zipUrl(), zip, bytes -> {
            if (status != null && bytes % (5L * 1024 * 1024) < 64 * 1024) {
                status.accept("Скачиваю… " + (bytes / (1024 * 1024)) + " МБ");
            }
        });

        if (status != null) {
            status.accept("Распаковываю…");
        }
        Path extracted = work.resolve("extracted");
        unzip(zip, extracted);
        Path newAppDir = findAppRoot(extracted).orElseThrow(() -> new IOException(
                "В архиве не найден " + AppDefaults.EXE_NAME
        ));

        if (status != null) {
            status.accept("Запускаю установщик обновления…");
        }
        Path bat = work.resolve("apply-update.bat");
        writeUpdaterBat(bat);
        launchUpdater(bat, installDir, newAppDir);
    }

    public static Optional<Path> findInstallDir() {
        String jpackage = System.getProperty("jpackage.app-path");
        if (jpackage != null && !jpackage.isBlank()) {
            Path exe = Path.of(jpackage).toAbsolutePath().normalize();
            Path dir = exe.getParent();
            if (dir != null && Files.isRegularFile(dir.resolve(AppDefaults.EXE_NAME))) {
                return Optional.of(dir);
            }
        }

        Path cwd = Path.of("").toAbsolutePath().normalize();
        if (Files.isRegularFile(cwd.resolve(AppDefaults.EXE_NAME))) {
            return Optional.of(cwd);
        }

        try {
            URL loc = Main.class.getProtectionDomain().getCodeSource().getLocation();
            if (loc != null) {
                Path jar = Path.of(loc.toURI()).toAbsolutePath().normalize();
                Path parent = jar.getParent();
                if (parent != null && "app".equalsIgnoreCase(name(parent))) {
                    Path root = parent.getParent();
                    if (root != null && Files.isRegularFile(root.resolve(AppDefaults.EXE_NAME))) {
                        return Optional.of(root);
                    }
                }
                // рядом с jar
                if (parent != null && Files.isRegularFile(parent.resolve(AppDefaults.EXE_NAME))) {
                    return Optional.of(parent);
                }
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }

    static Optional<Path> findAppRoot(Path extractedRoot) throws IOException {
        if (Files.isRegularFile(extractedRoot.resolve(AppDefaults.EXE_NAME))) {
            return Optional.of(extractedRoot);
        }
        final Path[] found = {null};
        Files.walkFileTree(extractedRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (AppDefaults.EXE_NAME.equalsIgnoreCase(name(file))) {
                    found[0] = file.getParent();
                    return FileVisitResult.TERMINATE;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return Optional.ofNullable(found[0]);
    }

    /**
     * Распаковка zip. Устойчива к Windows Compress-Archive, который кладёт
     * каталоги JDK вроде {@code runtime/legal/java.base} как «файлы» без {@code /}.
     */
    static void unzip(Path zip, Path dest) throws IOException {
        Files.createDirectories(dest);
        try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String entryName = entry.getName().replace('\\', '/');
                Path out = dest.resolve(entryName).normalize();
                if (!out.startsWith(dest)) {
                    throw new IOException("Небезопасный путь в zip: " + entry.getName());
                }
                boolean dirEntry = entry.isDirectory() || entryName.endsWith("/");
                if (dirEntry) {
                    ensureDirectory(out);
                } else {
                    Path parent = out.getParent();
                    if (parent != null) {
                        ensureDirectory(parent);
                    }
                    // Маркер каталога без слэша (часто java.base): уже есть папка → пропуск
                    if (Files.isDirectory(out)) {
                        zis.closeEntry();
                        continue;
                    }
                    Files.copy(zis, out, StandardCopyOption.REPLACE_EXISTING);
                }
                zis.closeEntry();
            }
        }
    }

    /** Создать каталог; если на пути лежит файл-заглушка — убрать. */
    static void ensureDirectory(Path dir) throws IOException {
        if (dir == null) {
            return;
        }
        if (Files.isRegularFile(dir)) {
            Files.delete(dir);
        }
        Files.createDirectories(dir);
    }

    private static void writeUpdaterBat(Path bat) throws IOException {
        String exe = AppDefaults.EXE_NAME;
        String batBody = String.join("\r\n",
                "@echo off",
                "chcp 65001 >nul",
                "setlocal",
                "set \"INSTALL=%~1\"",
                "set \"NEW=%~2\"",
                "set \"EXE=" + exe + "\"",
                "if not exist \"%INSTALL%\\%EXE%\" (",
                "  echo Install dir missing: %INSTALL%",
                "  pause",
                "  exit /b 1",
                ")",
                "if not exist \"%NEW%\\%EXE%\" (",
                "  echo New build missing: %NEW%",
                "  pause",
                "  exit /b 1",
                ")",
                "set /a n=0",
                ":waitloop",
                "tasklist /FI \"IMAGENAME eq %EXE%\" 2>nul | find /I \"%EXE%\" >nul",
                "if errorlevel 1 goto docopy",
                "set /a n+=1",
                "if %n% GEQ 120 goto docopy",
                "timeout /t 1 /nobreak >nul",
                "goto waitloop",
                ":docopy",
                "xcopy \"%NEW%\\*\" \"%INSTALL%\\\" /E /Y /I /Q >nul",
                "if errorlevel 1 (",
                "  echo Copy failed",
                "  pause",
                "  exit /b 1",
                ")",
                "start \"\" \"%INSTALL%\\%EXE%\"",
                "endlocal",
                ""
        );
        Files.writeString(bat, batBody, StandardCharsets.UTF_8);
    }

    private static void launchUpdater(Path bat, Path installDir, Path newAppDir) throws IOException {
        new ProcessBuilder(
                "cmd.exe", "/c", "start", "\"ArbitrParser Updater\"", "/min",
                bat.toAbsolutePath().toString(),
                installDir.toAbsolutePath().toString(),
                newAppDir.toAbsolutePath().toString()
        )
                .directory(bat.getParent() == null ? null : bat.getParent().toFile())
                .start();
    }

    private static String name(Path p) {
        Path fn = p.getFileName();
        return fn == null ? "" : fn.toString();
    }
}
