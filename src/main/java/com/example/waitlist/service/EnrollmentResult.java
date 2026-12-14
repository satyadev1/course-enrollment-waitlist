package com.example.waitlist.service;

import java.util.List;

/**
 * What happened to an enroll or drop request. promotedLearnerId is null when nobody was promoted;
 * waitlistPosition is 1-based and 0 when the learner is not on the waitlist.
 */
public record EnrollmentResult(Outcome outcome,
                               Long learnerId,
                               String message,
                               Long promotedLearnerId,
                               List<Long> removedFromWaitlist,
                               int waitlistPosition) {

    public EnrollmentResult {
        removedFromWaitlist = List.copyOf(removedFromWaitlist);
    }

    static EnrollmentResult of(Outcome outcome, Long learnerId, String message) {
        return new EnrollmentResult(outcome, learnerId, message, null, List.of(), 0);
    }
}
