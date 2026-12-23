package dev.systemdesignlab.shortener;

import java.time.Instant;
import io.swagger.v3.oas.annotations.media.Schema;

record CreateLinkRequest(
        @Schema(description = "Absolute HTTP or HTTPS URL", example = "https://example.com/articles/design", requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 2048)
        String longUrl,
        @Schema(description = "Optional case-sensitive alias; omit for automatic allocation", example = "design-notes", minLength = 3, maxLength = 40)
        String customAlias,
        @Schema(description = "Optional absolute UTC expiry; omit for no expiration", example = "2030-01-01T00:00:00Z")
        Instant expiresAt) {}
record LinkRecord(String code, String longUrl, Instant createdAt, Instant expiresAt) {}
record LinkResponse(String code, String longUrl, String shortPath, Instant createdAt, Instant expiresAt, boolean expired) {
    static LinkResponse from(LinkRecord link, Instant now) {
        return new LinkResponse(link.code(), link.longUrl(), "/r/" + link.code(), link.createdAt(), link.expiresAt(), LinkRules.expired(link.expiresAt(), now));
    }
}
record ApiError(String message) {}
