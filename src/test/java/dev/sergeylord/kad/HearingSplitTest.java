package dev.sergeylord.kad;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HearingSplitTest {

    @Test
    void splitsDateTimeAndHall() {
        var hi = KadSearchClient.splitHearing(
                "01.12.2026, 10:20 , Зал судебных заседаний № 5079");
        assertEquals("01.12.2026", hi.date());
        assertEquals("10:20", hi.time());
        assertEquals("Зал судебных заседаний № 5079", hi.hall());
    }

    @Test
    void dateAndTimeOnly() {
        var hi = KadSearchClient.splitHearing("15.09.2026, 10:30");
        assertEquals("15.09.2026", hi.date());
        assertEquals("10:30", hi.time());
        assertEquals("", hi.hall());
    }

    @Test
    void blankIsEmpty() {
        var hi = KadSearchClient.splitHearing("  ");
        assertEquals("", hi.date());
        assertEquals("", hi.time());
        assertEquals("", hi.hall());
    }
}
