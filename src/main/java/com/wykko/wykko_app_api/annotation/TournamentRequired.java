package com.wykko.wykko_app_api.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Requires an existing tournament before a public Spring service method runs.
 *
 * <p>Use {@code @TournamentRequired} for writes. The proxy checks that the tournament is open
 * and holds its database row lock until the transaction ends, so the write and tournament
 * closure cannot bypass each other's checks. A closed tournament yields
 * {@code 409 TOURNAMENT_CLOSED}.
 *
 * <p>Use {@code @TournamentRequired(readOnly = true)} for reads. The proxy verifies existence
 * in a read-only transaction, and both open and closed tournaments are readable without
 * acquiring a tournament write lock.
 *
 * <p>Call the method through its injected Spring service bean so the proxy runs. Event
 * assignment and other operation-specific permission checks belong in the service or
 * security configuration. Tournament closure manages its own transaction so retries can
 * return the saved closed state.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TournamentRequired {
    /**
     * {@return whether the proxy should use read-only mode} Defaults to {@code false} for writes.
     */
    boolean readOnly() default false;

    /**
     * {@return the zero-based position of the {@link Long} tournament ID parameter}
     * Defaults to {@code 0}. For a method that takes the account first and the tournament ID
     * second, set {@code tournamentIdArgument = 1}.
     */
    int tournamentIdArgument() default 0;

    /**
     * {@return whether a missing tournament should yield {@code 404 EVENT_NOT_FOUND}}
     * Enable this to preserve an event-scoped API contract. Defaults to {@code false},
     * which yields {@code 404 TOURNAMENT_NOT_FOUND}.
     */
    boolean eventNotFoundOnMissingTournament() default false;
}
