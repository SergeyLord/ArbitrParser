package dev.sergeylord.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionComparatorTest {

    @Test
    void comparesTagsAndSemver() {
        assertTrue(VersionComparator.isNewer("v1.4", "1.3.0"));
        assertTrue(VersionComparator.isNewer("1.4.0", "1.3"));
        assertFalse(VersionComparator.isNewer("1.3.0", "v1.3"));
        assertFalse(VersionComparator.isNewer("1.2", "1.3.0"));
        assertEquals(0, VersionComparator.compare("v1.3.0", "1.3"));
    }
}
