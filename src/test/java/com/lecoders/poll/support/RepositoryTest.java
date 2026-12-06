package com.lecoders.poll.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared setup for tests of the database-backed repositories: starts only the JPA part of the
 * application against its own in-memory H2 database, and does <b>not</b> wrap each test in a
 * transaction, so every repository call commits exactly as it does in the running service
 * (including unique-constraint violations). Add {@code @Import} for the repository classes a
 * test needs, and {@code @DirtiesContext(classMode = AFTER_EACH_TEST_METHOD)} when every test
 * must start from an empty database (for example to check that ids start at 1).
 *
 * <p>AI-generated with Claude (Anthropic); reviewed by Aliasgar Sakarwala (as8199).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public @interface RepositoryTest {
}
