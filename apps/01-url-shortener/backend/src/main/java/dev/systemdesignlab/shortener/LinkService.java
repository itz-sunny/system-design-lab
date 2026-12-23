package dev.systemdesignlab.shortener;

import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class LinkService {
    private final LinkRepository repository;
    private final Clock clock;

    LinkService(LinkRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    LinkResponse create(CreateLinkRequest request) {
        if (request == null) throw new IllegalArgumentException("Request body is required.");
        String longUrl = LinkRules.destination(request.longUrl());
        String alias = LinkRules.alias(request.customAlias());
        LinkRules.validateExpiry(request.expiresAt(), clock.instant());

        if (alias != null) {
            var link = repository.insert(alias, longUrl, request.expiresAt())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "That alias is already taken."));
            return LinkResponse.from(link, clock.instant());
        }

        // A custom alias may have claimed a sequence-derived code. The DB PK is authoritative.
        for (int attempt = 0; attempt < 10; attempt++) {
            var result = repository.insert(Base62.encode(repository.nextId()), longUrl, request.expiresAt());
            if (result.isPresent()) return LinkResponse.from(result.get(), clock.instant());
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not allocate a short code. Please try again.");
    }

    LinkRecord get(String code) {
        if (!LinkRules.validCode(code)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Short link not found.");
        return repository.find(code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Short link not found."));
    }

    LinkResponse details(String code) {
        return LinkResponse.from(get(code), clock.instant());
    }

    String redirect(String code) {
        LinkRecord link = get(code);
        Instant now = clock.instant();
        if (LinkRules.expired(link.expiresAt(), now)) throw new ResponseStatusException(HttpStatus.GONE, "This short link has expired.");
        return link.longUrl();
    }
}
