package com.lecoders.poll;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Boot entry point for the poll service.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
@SpringBootApplication
// PMD UseUtilityClass is a false positive here: Spring instantiates this class as a
// configuration bean, so it cannot have the private constructor PMD suggests.
@SuppressWarnings("PMD.UseUtilityClass")
public class PollApplication {

    /**
     * Starts the poll service.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        SpringApplication.run(PollApplication.class, args);
    }
}
