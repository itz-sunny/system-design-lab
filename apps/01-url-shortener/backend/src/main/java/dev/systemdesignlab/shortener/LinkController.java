package dev.systemdesignlab.shortener;

import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class LinkController {
    private final LinkService links;
    LinkController(LinkService links) { this.links = links; }

    @PostMapping("/api/urls")
    ResponseEntity<LinkResponse> create(@RequestBody CreateLinkRequest request) {
        LinkResponse created = links.create(request);
        return ResponseEntity.created(URI.create("/api/urls/" + created.code())).cacheControl(CacheControl.noStore()).body(created);
    }

    @GetMapping("/api/urls/{code}")
    ResponseEntity<LinkResponse> details(@PathVariable String code) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(links.details(code));
    }

    @GetMapping("/r/{code}")
    ResponseEntity<Void> redirect(@PathVariable String code) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(links.redirect(code))).cacheControl(CacheControl.noStore()).build();
    }
}
