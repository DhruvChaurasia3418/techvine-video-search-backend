/*
 * Handles HTTP requests from the React app.
 * search() validates the term, spends a token if available, and queries H2.
 * rateLimitStatus() returns the bucket balance without spending a token.
 * searchHeaders() adds rate-limit details to the search response.
 */
package dev.techvine.demo.controller;

import dev.techvine.demo.repository.VideoRepository;
import dev.techvine.demo.service.TokenBucket;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class VideoController {
    private final VideoRepository videos;
    private final TokenBucket bucket;

    /** Receives the database reader and the shared token bucket. */
    VideoController(VideoRepository videos, TokenBucket bucket) {
        this.videos = videos;
        this.bucket = bucket;
    }

    /** Validates the search, spends one token, and queries H2 if the request is allowed. */
    @GetMapping("/api/videos/search")
    ResponseEntity<?> search(@RequestParam("q") String query) {
        String term = query.strip();
        if (term.isEmpty() || term.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a search term of 1 to 120 characters.");
        }

        TokenBucket.Decision decision = bucket.tryConsume();
        HttpHeaders headers = searchHeaders(decision.status());
        if (!decision.allowed()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .headers(headers)
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(decision.status().secondsUntilRefill()))
                    .body(Map.of("message", "Too many searches. Wait for the next token."));
        }

        return ResponseEntity.ok().headers(headers).body(videos.findByTitle(term));
    }

    /** Shows the bucket balance for this search in the browser's Network tab. */
    private static HttpHeaders searchHeaders(TokenBucket.Status status) {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore());
        headers.set("X-RateLimit-Limit", Integer.toString(status.capacity()));
        headers.set("X-RateLimit-Remaining", Integer.toString(status.remaining()));
        headers.set("X-RateLimit-Refill-Seconds", Long.toString(status.refillEverySeconds()));
        headers.set("X-RateLimit-Next-Token-Seconds", Long.toString(status.secondsUntilRefill()));
        return headers;
    }

    /** Returns the latest token balance without charging the page for checking it. */
    @GetMapping("/api/rate-limit")
    ResponseEntity<TokenBucket.Status> rateLimitStatus() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(bucket.status());
    }
}
