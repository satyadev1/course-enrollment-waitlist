package com.example.waitlist.service;

import com.example.waitlist.repository.InMemoryLearnerRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static com.example.waitlist.service.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class LearnerServiceTest {

    private static final Clock CLOCK = Clock.fixed(
            LocalDate.of(2026, 12, 14).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private final InMemoryLearnerRepository learners = new InMemoryLearnerRepository();
    private final LearnerService service = new LearnerService(learners, CLOCK);

    @Test
    void registerAssignsIncrementingIds() {
        assertEquals(1L, service.register("Ana", LocalDate.of(2000, 1, 1), true).learnerId());
        assertEquals(2L, service.register("Ben", LocalDate.of(1990, 1, 1), true).learnerId());
        assertEquals(3L, service.register("Cal", LocalDate.of(2001, 1, 1), false).learnerId());
    }

    @Test
    void sameNameGetsDifferentIds() {
        LearnerResult first = service.register("Ana", LocalDate.of(2000, 1, 1), true);
        LearnerResult second = service.register("Ana", LocalDate.of(1995, 1, 1), true);

        assertEquals(SAVED, first.outcome());
        assertEquals(SAVED, second.outcome());
        assertNotEquals(first.learnerId(), second.learnerId());
    }

    @Test
    void badDataIsRejectedAndNothingIsSaved() {
        assertEquals(INVALID_LEARNER, service.register(" ", LocalDate.of(2000, 1, 1), true).outcome());
        assertEquals(INVALID_LEARNER, service.register(null, LocalDate.of(2000, 1, 1), true).outcome());
        assertEquals(INVALID_LEARNER, service.register("Ana", null, true).outcome());
        assertEquals(INVALID_LEARNER, service.register("Ana", LocalDate.of(2026, 12, 15), true).outcome());

        // no id was used up by the rejected requests
        assertEquals(1L, service.register("Ana", LocalDate.of(2000, 1, 1), true).learnerId());
    }

    @Test
    void setSubscriptionUpdatesTheLearner() {
        long ana = service.register("Ana", LocalDate.of(2000, 1, 1), true).learnerId();

        LearnerResult r = service.setSubscription(ana, false);

        assertEquals(SAVED, r.outcome());
        assertFalse(learners.findById(ana).orElseThrow().hasSubscription());
    }

    @Test
    void setSubscriptionForUnknownOrMissingId() {
        assertEquals(UNKNOWN_LEARNER, service.setSubscription(99L, true).outcome());
        assertEquals(INVALID_REQUEST, service.setSubscription(null, true).outcome());
    }
}
