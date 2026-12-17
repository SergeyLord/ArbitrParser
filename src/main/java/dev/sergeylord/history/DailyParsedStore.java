package dev.sergeylord.history;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.sergeylord.config.AppDefaults;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Какие дела уже обработали сегодня по ИНН — чтобы при лимите N брать следующие N, а не те же.
 * Счётчик сбрасывается на новый календарный день.
 */
public final class DailyParsedStore {

    private static final Type MAP_TYPE = new TypeToken<Map<String, Map<String, List<String>>>>() {
    }.getType();

    private static final int KEEP_DAYS = 14;

    private final Path file;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    public DailyParsedStore() {
        this(defaultFile());
    }

    public DailyParsedStore(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    public static Path defaultFile() {
        Path dir = Path.of(System.getProperty("user.home"), "." + AppDefaults.APP_DIR_NAME);
        return dir.resolve("daily-parsed.json");
    }

    /** Ключи дел (caseId и/или номер), уже взятые сегодня по этому ИНН. */
    public synchronized Set<String> keysForToday(String inn) {
        return keysFor(LocalDate.now(), inn);
    }

    public synchronized Set<String> keysFor(LocalDate day, String inn) {
        if (inn == null || inn.isBlank()) {
            return Set.of();
        }
        Map<String, Map<String, List<String>>> root = load();
        Map<String, List<String>> byInn = root.get(day.toString());
        if (byInn == null) {
            return Set.of();
        }
        List<String> keys = byInn.get(inn.trim());
        if (keys == null || keys.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(keys));
    }

    public synchronized void markToday(String inn, Iterable<String> keys) {
        mark(LocalDate.now(), inn, keys);
    }

    public synchronized void mark(LocalDate day, String inn, Iterable<String> keys) {
        if (inn == null || inn.isBlank() || keys == null) {
            return;
        }
        String innKey = inn.trim();
        Map<String, Map<String, List<String>>> root = load();
        Map<String, List<String>> byInn = root.computeIfAbsent(day.toString(), d -> new LinkedHashMap<>());
        LinkedHashSet<String> set = new LinkedHashSet<>(
                byInn.getOrDefault(innKey, List.of())
        );
        for (String key : keys) {
            if (key != null && !key.isBlank()) {
                set.add(key.trim());
            }
        }
        if (set.isEmpty()) {
            return;
        }
        byInn.put(innKey, new ArrayList<>(set));
        pruneOldDays(root, day);
        save(root);
    }

    /** Убрать одно дело из сегодняшнего списка по ИНН. */
    public synchronized boolean removeToday(String inn, String key) {
        return remove(LocalDate.now(), inn, key);
    }

    public synchronized boolean remove(LocalDate day, String inn, String key) {
        if (inn == null || inn.isBlank() || key == null || key.isBlank()) {
            return false;
        }
        String innKey = inn.trim();
        String keyTrim = key.trim();
        Map<String, Map<String, List<String>>> root = load();
        Map<String, List<String>> byInn = root.get(day.toString());
        if (byInn == null) {
            return false;
        }
        List<String> keys = byInn.get(innKey);
        if (keys == null || keys.isEmpty()) {
            return false;
        }
        LinkedHashSet<String> set = new LinkedHashSet<>(keys);
        if (!set.remove(keyTrim)) {
            return false;
        }
        if (set.isEmpty()) {
            byInn.remove(innKey);
            if (byInn.isEmpty()) {
                root.remove(day.toString());
            }
        } else {
            byInn.put(innKey, new ArrayList<>(set));
        }
        save(root);
        return true;
    }

    /** Очистить все дела за сегодня по ИНН. */
    public synchronized void clearToday(String inn) {
        clear(LocalDate.now(), inn);
    }

    public synchronized void clear(LocalDate day, String inn) {
        if (inn == null || inn.isBlank()) {
            return;
        }
        String innKey = inn.trim();
        Map<String, Map<String, List<String>>> root = load();
        Map<String, List<String>> byInn = root.get(day.toString());
        if (byInn == null) {
            return;
        }
        byInn.remove(innKey);
        if (byInn.isEmpty()) {
            root.remove(day.toString());
        }
        save(root);
    }

    private Map<String, Map<String, List<String>>> load() {
        if (!Files.isRegularFile(file)) {
            return new LinkedHashMap<>();
        }
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            Map<String, Map<String, List<String>>> map = gson.fromJson(json, MAP_TYPE);
            return map == null ? new LinkedHashMap<>() : new LinkedHashMap<>(map);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private void save(Map<String, Map<String, List<String>>> root) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, gson.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot save daily-parsed: " + e.getMessage(), e);
        }
    }

    private static void pruneOldDays(Map<String, Map<String, List<String>>> root, LocalDate today) {
        LocalDate keepFrom = today.minusDays(KEEP_DAYS);
        List<String> remove = new ArrayList<>();
        for (String day : root.keySet()) {
            try {
                if (LocalDate.parse(day).isBefore(keepFrom)) {
                    remove.add(day);
                }
            } catch (Exception ignored) {
                remove.add(day);
            }
        }
        remove.forEach(root::remove);
    }
}
