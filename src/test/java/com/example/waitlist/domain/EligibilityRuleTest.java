package com.example.waitlist.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static com.example.waitlist.domain.EligibilityRule.isEligible;
import static com.example.waitlist.domain.EligibilityRule.whyIneligible;
import static org.junit.jupiter.api.Assertions.*;

class EligibilityRuleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    @Test
    void adultWithSubscriptionIsEligible() {
        assertTrue(isEligible(new Learner("Ana", LocalDate.of(2000, 1, 1), true), TODAY));
    }

    @Test
    void eighteenthBirthdayTodayIsEligible() {
        assertTrue(isEligible(new Learner("Eve", LocalDate.of(2008, 12, 14), true), TODAY));
    }

    @Test
    void dayBeforeEighteenthBirthdayIsNotEligible() {
        assertEquals(Optional.of("must be 18 or older (age 17)"),
                whyIneligible(new Learner("Kid", LocalDate.of(2008, 12, 15), true), TODAY));
    }

    @Test
    void noSubscriptionIsNotEligible() {
        assertEquals(Optional.of("no active subscription"),
                whyIneligible(new Learner("Nia", LocalDate.of(1986, 1, 1), false), TODAY));
    }

    @Test
    void bothFailuresAreReported() {
        assertEquals(Optional.of("no active subscription; must be 18 or older (age 16)"),
                whyIneligible(new Learner("Xi", LocalDate.of(2010, 1, 1), false), TODAY));
    }
}
