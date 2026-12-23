package dev.systemdesignlab.shortener;
import java.time.Instant;
import java.util.HashSet;

public class DomainCheck {
    public static void main(String[] args) {
        check(Base62.encode(61).equals("z"));
        check(Base62.encode(62).equals("10"));
        check(Base62.encode(3844).equals("100"));
        var codes = new HashSet<String>();
        for (long i=1000000000L;i<1000010000L;i++) check(codes.add(Base62.encode(i)));
        check(LinkRules.destination("https://example.com/x?q=1").equals("https://example.com/x?q=1"));
        invalid(() -> LinkRules.destination("javascript:alert(1)"));
        invalid(() -> LinkRules.destination("https://user:pass@example.com"));
        invalid(() -> LinkRules.destination("https://example.com:65536"));
        invalid(() -> LinkRules.alias("bad/alias"));
        check(LinkRules.alias("my_123-").equals("my_123-"));
        Instant now = Instant.EPOCH;
        check(LinkRules.expired(now, now));
        check(!LinkRules.expired(now.plusSeconds(1), now));
        invalid(() -> LinkRules.validateExpiry(now, now));
        System.out.println("Base62, 10,000 unique values, URL validation, alias and expiry checks passed.");
    }
    static void check(boolean result) { if (!result) throw new AssertionError(); }
    static void invalid(Runnable r) {
        try { r.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected validation exception");
    }
}
