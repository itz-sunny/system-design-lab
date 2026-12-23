package dev.systemdesignlab.shortener;

import java.net.URI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Short links", description = "Create, inspect, and resolve short URLs")
class LinkController {
    private final LinkService links;
    LinkController(LinkService links) { this.links = links; }

    @Operation(summary = "Create a short link", description = "Omit customAlias to allocate a Base62 code; omit expiresAt for no expiry.")
    @ApiResponse(responseCode = "201", description = "Mapping created",
            headers = @Header(name = "Location", description = "Relative metadata endpoint", schema = @Schema(type = "string")),
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = LinkResponse.class)))
    @ApiResponse(responseCode = "400", description = "Invalid URL, alias, expiration or JSON",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Custom alias already exists",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Storage or code allocation unavailable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @PostMapping("/api/urls")
    ResponseEntity<LinkResponse> create(@RequestBody CreateLinkRequest request) {
        LinkResponse created = links.create(request);
        return ResponseEntity.created(URI.create("/api/urls/" + created.code())).cacheControl(CacheControl.noStore()).body(created);
    }

    @Operation(summary = "Inspect a short link", description = "Returns metadata even when a known link is expired.")
    @ApiResponse(responseCode = "200", description = "Mapping metadata",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = LinkResponse.class)))
    @ApiResponse(responseCode = "404", description = "Unknown code",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Storage unavailable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/api/urls/{code}")
    ResponseEntity<LinkResponse> details(@PathVariable("code") String code) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(links.details(code));
    }

    @Operation(summary = "Resolve a short link", description = "Responds with HTTP 302 and Location. Swagger UI may follow the external redirect; use curl -i to inspect 302 itself.")
    @ApiResponse(responseCode = "302", description = "Temporary redirect",
            headers = {
                    @Header(name = "Location", description = "Original HTTP(S) destination", schema = @Schema(type = "string", format = "uri")),
                    @Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))
            }, content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown code",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "410", description = "Known but expired link",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "503", description = "Storage unavailable",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiError.class)))
    @GetMapping("/r/{code}")
    ResponseEntity<Void> redirect(@PathVariable("code") String code) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(links.redirect(code))).cacheControl(CacheControl.noStore()).build();
    }
}
