/*
 * Starts the TechVine backend and enables the rate-limit settings.
 * main() launches Spring Boot, which starts the web server and initializes H2.
 */
package dev.techvine.demo;

import dev.techvine.demo.config.RateLimitProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(RateLimitProperties.class)
public class TechVineApplication {
    /** Starts Spring Boot, the embedded web server, and H2. */
    public static void main(String[] args) {
        SpringApplication.run(TechVineApplication.class, args);
    }
}
