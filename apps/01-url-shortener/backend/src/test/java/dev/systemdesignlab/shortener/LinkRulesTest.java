package dev.systemdesignlab.shortener;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class LinkRulesTest {
    @Test void encodingBoundaries() {
        assertEquals("0", Base62.encode(0));
        assertEquals("z", Base62.encode(61));
        assertEquals("10", Base62.encode(62));
        assertEquals("zz", Base62.encode(3843));
        assertThrows(IllegalArgumentException.class, () -> Base62.encode(-1));
    }

    @Test void urlValidation() {
        assertEquals("https://example.com/a?x=1#top", LinkRules.destination("https://example.com/a?x=1#top"));
        for (String url : new String[]{"javascript:alert(1)", "https://", "https://evil.example@trusted.example", "ftp://example.com", "https://example.com/white space", "https://example.com:99999"}) {
            assertThrows(IllegalArgumentException.class, () -> LinkRules.destination(url), url);
        }
    }

    @Test void aliasAndExpiry() {
        assertEquals("My-link_1", LinkRules.alias("My-link_1"));
        assertNull(LinkRules.alias(""));
        assertThrows(IllegalArgumentException.class, () -> LinkRules.alias("a/b"));
        Instant now = Instant.parse("2026-12-23T00:00:00Z");
        assertTrue(LinkRules.expired(now, now));
        assertFalse(LinkRules.expired(now.plusSeconds(1), now));
        assertThrows(IllegalArgumentException.class, () -> LinkRules.validateExpiry(now, now));
        assertDoesNotThrow(() -> LinkRules.validateExpiry(now.plusSeconds(1), now));
    }
}
