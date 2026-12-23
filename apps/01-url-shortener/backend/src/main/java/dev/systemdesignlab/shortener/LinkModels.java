package dev.systemdesignlab.shortener;

import java.time.Instant;

record CreateLinkRequest(String longUrl, String customAlias, Instant expiresAt) {}
record LinkRecord(String code, String longUrl, Instant createdAt, Instant expiresAt) {}
record LinkResponse(String code, String longUrl, String shortPath, Instant createdAt, Instant expiresAt, boolean expired) {
    static LinkResponse from(LinkRecord link, Instant now) {
        return new LinkResponse(link.code(), link.longUrl(), "/r/" + link.code(), link.createdAt(), link.expiresAt(), LinkRules.expired(link.expiresAt(), now));
    }
}
record ApiError(String message) {}
