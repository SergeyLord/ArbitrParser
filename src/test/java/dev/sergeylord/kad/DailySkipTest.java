package dev.sergeylord.kad;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DailySkipTest {

    @Test
    void skipMatchesCaseIdOrNumber() {
        KadCase c = new KadCase(
                "uuid-1", "А40-1/2026", "и", "суд", "судья", "01.01.2026",
                List.of(), List.of(), "", "", "", "", "", ""
        );
        assertTrue(KadSearchClient.isSkipped(c, Set.of("uuid-1")));
        assertTrue(KadSearchClient.isSkipped(c, Set.of("А40-1/2026")));
        assertFalse(KadSearchClient.isSkipped(c, Set.of("other")));
        assertEquals("А40-1/2026", KadSearchClient.dailyKey(c));
    }
}
