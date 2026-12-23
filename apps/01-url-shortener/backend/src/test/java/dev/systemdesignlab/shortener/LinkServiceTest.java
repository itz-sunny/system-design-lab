package dev.systemdesignlab.shortener;

import java.time.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LinkServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-23T00:00:00Z");
    private final LinkRepository repository = mock(LinkRepository.class);
    private final LinkService service = new LinkService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test void customAliasConflict() {
        when(repository.insert("demo", "https://example.com", null)).thenReturn(Optional.empty());
        var e = assertThrows(ResponseStatusException.class, () -> service.create(new CreateLinkRequest("https://example.com", "demo", null)));
        assertEquals(409, e.getStatusCode().value());
    }

    @Test void generatedCodeRetriesCollision() {
        when(repository.nextId()).thenReturn(1000000000L, 1000000001L);
        when(repository.insert(Base62.encode(1000000000L), "https://example.com", null)).thenReturn(Optional.empty());
        String code = Base62.encode(1000000001L);
        when(repository.insert(code, "https://example.com", null)).thenReturn(Optional.of(new LinkRecord(code, "https://example.com", NOW, null)));
        assertEquals("/r/" + code, service.create(new CreateLinkRequest("https://example.com", null, null)).shortPath());
        verify(repository, times(2)).nextId();
    }

    @Test void redirectsAndExpiry() {
        when(repository.find("active")).thenReturn(Optional.of(new LinkRecord("active", "https://example.com", NOW, null)));
        when(repository.find("expired")).thenReturn(Optional.of(new LinkRecord("expired", "https://example.com", NOW.minusSeconds(60), NOW)));
        when(repository.find("missing")).thenReturn(Optional.empty());
        assertEquals("https://example.com", service.redirect("active"));
        assertEquals(410, assertThrows(ResponseStatusException.class, () -> service.redirect("expired")).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.redirect("missing")).getStatusCode().value());
    }
}
