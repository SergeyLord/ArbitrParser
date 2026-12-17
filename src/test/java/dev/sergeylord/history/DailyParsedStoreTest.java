package dev.sergeylord.history;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailyParsedStoreTest {

    @TempDir
    Path tmp;

    @Test
    void marksAndLoadsPerDayAndInn() {
        DailyParsedStore store = new DailyParsedStore(tmp.resolve("daily-parsed.json"));
        LocalDate day = LocalDate.of(2026, 12, 17);

        store.mark(day, "7725776121", Set.of("id-1", "id-2"));
        store.mark(day, "7725776121", Set.of("id-3"));
        store.mark(day, "9999999999", Set.of("other"));

        assertEquals(Set.of("id-1", "id-2", "id-3"), store.keysFor(day, "7725776121"));
        assertEquals(Set.of("other"), store.keysFor(day, "9999999999"));
        assertTrue(store.keysFor(day.plusDays(1), "7725776121").isEmpty());

        assertTrue(store.remove(day, "7725776121", "id-2"));
        assertEquals(Set.of("id-1", "id-3"), store.keysFor(day, "7725776121"));

        store.clear(day, "7725776121");
        assertTrue(store.keysFor(day, "7725776121").isEmpty());
        assertEquals(Set.of("other"), store.keysFor(day, "9999999999"));
    }
}
