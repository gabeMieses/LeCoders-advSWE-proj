package com.lecoders.poll.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A clock that tests set and move by hand, so closing-time boundaries can be checked to the
 * millisecond without sleeping. Shared by the closing-time tests.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Gabriel Mieses.
 */
public class MutableClock extends Clock {

    /** The instant every test clock starts at. */
    public static final Instant START = Instant.parse("2026-12-10T12:00:00Z");

    private volatile Instant now;

    /** Creates a clock showing {@link #START}. */
    public MutableClock() {
        this.now = START;
    }

    /**
     * Sets the current time.
     *
     * @param instant the new current time
     */
    public void set(Instant instant) {
        this.now = instant;
    }

    /**
     * Moves the current time forward.
     *
     * @param amount how far to move it
     */
    public void advance(Duration amount) {
        this.now = now.plus(amount);
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    /**
     * Replaces the application's system clock with a {@link MutableClock} in a Spring test
     * context. Import it with {@code @Import(MutableClock.Config.class)} and autowire the
     * {@link MutableClock}.
     */
    @TestConfiguration
    public static class Config {
        /**
         * Provides the test clock, preferred over the application's system clock.
         *
         * @return a clock showing {@link #START}
         */
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock();
        }
    }
}
