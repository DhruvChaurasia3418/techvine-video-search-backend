# TechVine Java Backend Walkthrough

Use this guide to run the backend in IntelliJ, trace a search request, and find the Java method responsible for each step.

This Spring Boot application searches TechVine video titles in H2. The search controller validates the term, checks the token bucket, and queries H2 if it can spend a token. The bucket starts with **5 tokens** and adds **1 token every 20 seconds** up to its capacity.

For the full demo with a search form and live token meter, run the companion app alongside the API. [TechVine video-search frontend](https://github.com/DhruvChaurasia3418/techvine-video-search-frontend)

## Run the Java project

Open `pom.xml` as a Maven project, select a Java 21 JDK, and run `TechVineApplication.main()` from your IDE. To run the app from a terminal, install Maven and run these commands.

```sh
git clone https://github.com/DhruvChaurasia3418/techvine-video-search-backend.git
cd techvine-video-search-backend
mvn spring-boot:run
```

The server listens on `127.0.0.1:8080`. Open the status endpoint to check that it started. If you choose a different backend port, update the proxy target in the frontend's `vite.config.js` and restart Vite. [Local token bucket status](http://127.0.0.1:8080/api/rate-limit)

## Follow one search

```mermaid
flowchart LR
    A["GET /api/videos/search?q=Arcade"] --> B["VideoController.search()"]
    B -->|Valid search term| C["TokenBucket.tryConsume()"]
    B -->|Invalid search term| D["400 Bad Request"]
    C -->|Token spent| E["VideoRepository.findByTitle()"]
    E --> F[("H2 videos table")]
    F --> G["200 and matching videos"]
    C -->|Bucket empty| H["429 and Retry-After"]
```

1. Spring MVC reads `q=Arcade` from the URL and calls `VideoController.search()`. The controller trims and validates the term.
2. For a valid term, the controller calls `TokenBucket.tryConsume()` to calculate any due refills and attempt to spend one token.
3. If the bucket is empty, the controller returns `429 Too Many Requests` with `Retry-After`. H2 is queried only when the bucket has granted a token.
4. Spring Data JPA generates a query for titles that contain `Arcade` in any letter case. Hibernate loads each matching H2 row as a `Video` entity. Spring MVC serializes the list into JSON for the `200 OK` response.

## Java files and methods

The application packages are under [`src/main/java/dev/techvine/demo`](src/main/java/dev/techvine/demo/). IntelliJ shows these folders as Java packages.

```text
dev/techvine/demo/
├── TechVineApplication.java
├── config/
│   └── RateLimitProperties.java
├── controller/
│   └── VideoController.java
├── model/
│   └── Video.java
├── repository/
│   └── VideoRepository.java
└── service/
    └── TokenBucket.java
```

### [TechVineApplication.java](src/main/java/dev/techvine/demo/TechVineApplication.java)

The application entry point. Its position above the other packages lets Spring discover their components. `@EnableConfigurationProperties` loads the settings into `RateLimitProperties`.

| Method | What it does |
| --- | --- |
| `main(String[] args)` | Calls `SpringApplication.run()`. Spring creates the application components, starts the embedded web server, and initializes H2 from the SQL files. |

### [RateLimitProperties.java](src/main/java/dev/techvine/demo/config/RateLimitProperties.java)

`@ConfigurationProperties("demo.rate-limit")` maps the corresponding settings in `application.properties` to a Java record. Spring converts `20s` to a `Duration`. The record generates the `capacity()` and `refillInterval()` accessors used by the bucket constructor.

### [TokenBucket.java](src/main/java/dev/techvine/demo/service/TokenBucket.java)

The service that holds the current token count, the maximum capacity, the refill interval, and the last accounted refill time. All searches in this Spring Boot process share this instance.

| Method | What it does |
| --- | --- |
| `TokenBucket(RateLimitProperties properties)` | Reads the JVM's elapsed-time clock and converts the readings to milliseconds. Wall-clock adjustments do not affect the refill calculation. |
| `TokenBucket(RateLimitProperties properties, LongSupplier clockMillis)` | Validates a positive capacity and a refill interval in whole seconds. Starts with a full bucket and lets tests supply a clock they control. |
| `tryConsume()` | Reads the clock, applies any due refills, and subtracts one token if available. Returns a `Decision` with the outcome and the balance from that same operation. |
| `status()` | Applies any due refills and returns a `Status` without spending a token. The React token meter uses this data. |
| `refill(long nowMs)` | Divides elapsed milliseconds by the refill interval to count completed intervals. Adds one token per interval up to capacity and advances the refill time even when the bucket is full. |
| `snapshot(long nowMs)` | Builds the `Status` record and rounds up the seconds until the next token. A full bucket reports zero seconds until refill. |

The refill happens when a search or status read touches the bucket. For example, if the bucket was empty and 45 seconds have elapsed since the last accounted refill, `refill()` adds two tokens and keeps the remaining five seconds toward the next one. A call to `tryConsume()` immediately uses one of those two tokens, so it returns a balance of one. The refill times advance from application startup. An empty bucket may therefore wait anywhere from almost zero to 20 seconds for the next token, depending on where it is in the interval.

`tryConsume()` and `status()` are `synchronized`. If two searches arrive while only one token is available, the first spends it while holding the lock. The second then sees an empty bucket if a refill is still pending. The bucket releases its lock when it returns the decision, before the repository query.

### [VideoController.java](src/main/java/dev/techvine/demo/controller/VideoController.java)

Defines the two JSON endpoints used by the React app.

| Method | What it does |
| --- | --- |
| `VideoController(VideoRepository videos, TokenBucket bucket)` | Receives the repository for title searches and the bucket for status reads. |
| `search(@RequestParam("q") String query)` | Handles `GET /api/videos/search`. Strips surrounding whitespace, accepts a term of 1 to 120 characters, and calls `bucket.tryConsume()`. A rejection returns `429` with `Retry-After`. An allowed search calls `videos.findByTitle()` and returns `200` with a list, which is empty when there are zero matches. |
| `searchHeaders(TokenBucket.Status status)` | Builds the rate-limit headers for the browser's Network tab and adds `Cache-Control: no-store`. |
| `rateLimitStatus()` | Handles `GET /api/rate-limit`. Returns the latest balance and timing fields with `Cache-Control: no-store` so the meter can show a fresh value. |

A missing or invalid `q` returns `400 Bad Request` before the token check. A valid search spends one token if allowed, including a search with zero matches.

### [VideoRepository.java](src/main/java/dev/techvine/demo/repository/VideoRepository.java)

A Spring Data interface that extends `JpaRepository<Video, UUID>`. `Video` is the entity and `UUID` is its primary-key type. Spring Data supplies the repository implementation at startup.

| Method | What it does |
| --- | --- |
| `findByTitle(String query)` | Sets case-insensitive alphabetical ordering by title, then UUID to break ties. Passes the search term and sort order to the derived query. |
| `findByTitleContainingIgnoreCase(String title, Sort order)` | Tells Spring Data to find titles containing the given term and ignore letter case. Spring Data generates the query from the method name and treats `%` and `_` in the term as literal characters. |

Read the method name as `findBy` + `Title` + `Containing` + `IgnoreCase`. Spring Data binds the search term as a parameter. Hibernate translates the query into SQL for H2. [Spring Data JPA query methods](https://docs.spring.io/spring-data/jpa/reference/3.5/jpa/query-methods.html)

### [Video.java](src/main/java/dev/techvine/demo/model/Video.java)

The JPA entity that represents one video. `@Table(name = "videos")` maps the class to H2's `videos` table, `@Id` identifies its primary key, and `@Column(name = "youtube_url")` maps the Java field `youtubeUrl` to the database column.

| Method | What it does |
| --- | --- |
| `Video()` | Gives Hibernate a no-argument constructor it can use when loading a database row. |
| `getId()`, `getTitle()`, and `getYoutubeUrl()` | Expose the three values that Spring serializes as `id`, `title`, and `youtubeUrl` in the search response. |

## Configuration and data files

| File | What it does |
| --- | --- |
| [`pom.xml`](pom.xml) | Configures Java 21 and Spring Boot 3.5.16. Adds Spring Web, Spring Data JPA with Hibernate, H2, and the test dependencies. |
| [`application.properties`](src/main/resources/application.properties) | Binds the app to the local machine, configures the in-memory H2 connection, enables UTF-8 SQL initialization, and sets the bucket policy. `ddl-auto=validate` has Hibernate check the schema created by the SQL scripts. |
| [`schema.sql`](src/main/resources/schema.sql) | Creates `videos` with a UUID primary key, a required title, and a unique required YouTube URL. |
| [`data.sql`](src/main/resources/data.sql) | Seeds H2 at startup with 921 public uploads from the [TechVine uploads playlist](https://www.youtube.com/playlist?list=UU6h6gIdnRJkQVUDnGlGKS2A). Search uses this local snapshot. |

Restarting the backend reloads the video table and starts a fresh full bucket. The search does not call YouTube. The video links are used for playback from the browser.

## Inspect the HTTP responses

| Endpoint | Behavior |
| --- | --- |
| `GET /api/videos/search?q=Arcade` | A valid search costs one token when allowed. Returns `200 OK` with a JSON array containing `id`, `title`, and `youtubeUrl` for each video. A missing or invalid term returns `400`. An empty bucket returns `429`. |
| `GET /api/rate-limit` | Returns the capacity, balance, and refill timing without spending a token. |

Use these URLs as GET requests in Postman or run the commands below. On Windows, use `curl.exe`.

```sh
curl -i "http://127.0.0.1:8080/api/videos/search?q=Arcade"
curl -i "http://127.0.0.1:8080/api/rate-limit"
```

The search returns an array of video records. This is the status response for a full bucket.

```json
{
  "capacity": 5,
  "remaining": 5,
  "refillEverySeconds": 20,
  "secondsUntilRefill": 0
}
```

| Search response header | Meaning |
| --- | --- |
| `X-RateLimit-Limit` | Capacity of the bucket. |
| `X-RateLimit-Remaining` | Tokens left after this request's attempt. |
| `X-RateLimit-Refill-Seconds` | Seconds between new tokens. |
| `X-RateLimit-Next-Token-Seconds` | Rounded-up wait for the next token. |
| `Retry-After` | Present on `429` responses. Tells the client how many seconds to wait before retrying. |

For the live demo, start with a full bucket and search repeatedly until it reaches zero. One more search before the next refill returns `429`. Wait for one token and search again to see `200`. If a refill occurs while you are clicking, the live bucket count shows when to make the final attempt.

## What the tests cover

Run `mvn test` from the repository root.

[`TokenBucketTest.java`](src/test/java/dev/techvine/demo/service/TokenBucketTest.java) lives in the same package as `TokenBucket` and supplies a fake clock via `AtomicLong`. The tests use a two-token bucket and a five-second interval so the assertions can jump directly to each boundary.

- `spendsEachTokenOnceAndAddsOneAtTheRefillBoundary()` spends the initial tokens, checks that an empty bucket remains empty just before the boundary, and verifies that the next refill allows exactly one more request.
- `capsRefillsAndKeepsTheUnfinishedInterval()` advances the clock across several intervals, checks that a full bucket stays capped, and verifies that the leftover time counts toward the next refill.

## Explain the design in the video

**Capacity sets the burst. Refill sets the sustained rate.** Five available tokens can admit five searches at once. Once that burst is spent, adding one token every 20 seconds supports about three searches per minute over time.

**The controller handles HTTP and the bucket handles time and tokens.** Students can see the allow or reject decision alongside the search in `search()`. The bucket remains easy to test with a fake clock.

**This quota is shared within one process.** Everyone using this backend spends from the same balance. Separate per-user budgets would require a bucket per identity. Multiple backend processes each get their own local balance. One quota across replicas would require shared state or enforcement at a common boundary such as an API gateway.
