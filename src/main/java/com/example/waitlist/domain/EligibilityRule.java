package com.example.waitlist.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Prerequisite: an active subscription AND age 18 or over on the given day. */
public final class EligibilityRule {

    public static final int MIN_AGE = 18;

    private EligibilityRule() {
    }

    public static Optional<String> whyIneligible(Learner learner, LocalDate today) {
        List<String> reasons = new ArrayList<>();
        if (!learner.hasSubscription()) {
            reasons.add("no active subscription");
        }
        int age = learner.getAge(today);
        if (age < MIN_AGE) {
            reasons.add("must be " + MIN_AGE + " or older (age " + age + ")");
        }
        return reasons.isEmpty() ? Optional.empty() : Optional.of(String.join("; ", reasons));
    }

    public static boolean isEligible(Learner learner, LocalDate today) {
        return whyIneligible(learner, today).isEmpty();
    }
}
