package com.example.waitlist.service;

import com.example.waitlist.domain.Learner;
import com.example.waitlist.repository.LearnerRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import static com.example.waitlist.service.Outcome.*;

/** Registers learners and changes their subscription. Bad data comes back as a result, not an exception. */
public final class LearnerService {

    private final LearnerRepository learners;
    private final Clock clock;

    public LearnerService(LearnerRepository learners, Clock clock) {
        this.learners = learners;
        this.clock = clock;
    }

    public LearnerResult register(String name, LocalDate dateOfBirth, boolean hasSubscription) {
        LocalDate today = LocalDate.now(clock);
        if (name == null || name.isBlank()) {
            return new LearnerResult(INVALID_LEARNER, null, "name is required");
        }
        if (dateOfBirth == null) {
            return new LearnerResult(INVALID_LEARNER, null, "date of birth is required");
        }
        if (dateOfBirth.isAfter(today)) {
            return new LearnerResult(INVALID_LEARNER, null, "date of birth " + dateOfBirth + " is in the future");
        }
        Learner learner = learners.save(new Learner(name, dateOfBirth, hasSubscription));
        return new LearnerResult(SAVED, learner.getId(), "registered " + learner + ", age " + learner.getAge(today)
                + ", subscription " + yesNo(hasSubscription));
    }

    public LearnerResult setSubscription(Long learnerId, boolean hasSubscription) {
        if (learnerId == null) {
            return new LearnerResult(INVALID_REQUEST, null, "learner id is required");
        }
        Optional<Learner> found = learners.findById(learnerId);
        if (found.isEmpty()) {
            return new LearnerResult(UNKNOWN_LEARNER, learnerId, "unknown learner #" + learnerId);
        }
        Learner learner = found.get();
        learner.setHasSubscription(hasSubscription);
        learners.save(learner);
        return new LearnerResult(SAVED, learnerId, learner + " subscription set to " + yesNo(hasSubscription));
    }

    private static String yesNo(boolean value) {
        return value ? "yes" : "no";
    }
}
