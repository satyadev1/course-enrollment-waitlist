package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.EligibilityRule;
import com.example.waitlist.domain.Learner;
import com.example.waitlist.repository.LearnerRepository;
import com.example.waitlist.repository.OfferingRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import static com.example.waitlist.service.Outcome.*;

/** Enroll, drop and waitlist promotion for one course offering. */
public final class EnrollmentService {

    private final OfferingRepository offerings;
    private final LearnerRepository learners;
    private final String offeringId;
    private final Clock clock;
    // One offering, one lock: every check-then-act on seats and the waitlist runs while holding it.
    private final ReentrantLock lock = new ReentrantLock();

    public EnrollmentService(OfferingRepository offerings, LearnerRepository learners, String offeringId, Clock clock) {
        this.offerings = offerings;
        this.learners = learners;
        this.offeringId = offeringId;
        this.clock = clock;
        if (offerings.findById(offeringId).isEmpty()) {
            throw new IllegalArgumentException("unknown offering: " + offeringId);
        }
    }

    public EnrollmentResult enroll(Long learnerId) {
        if (learnerId == null) {
            return EnrollmentResult.of(INVALID_REQUEST, null, "learner id is required");
        }
        lock.lock();
        try {
            CourseOffering offering = load();
            Optional<Learner> found = learners.findById(learnerId);
            if (found.isEmpty()) {
                return EnrollmentResult.of(UNKNOWN_LEARNER, learnerId, "unknown learner #" + learnerId);
            }
            Learner learner = found.get();
            // Eligibility before duplicates (engineer's decision): a lapsed learner hears why, and keeps any place they hold.
            Optional<String> why = EligibilityRule.whyIneligible(learner, LocalDate.now(clock));
            if (why.isPresent()) {
                String place = offering.isEnrolled(learnerId) ? " (still enrolled)"
                        : offering.isWaitlisted(learnerId) ? " (still on the waitlist; removed if still ineligible when they reach the front)" : "";
                return EnrollmentResult.of(PREREQUISITE_NOT_MET, learnerId,
                        learner + " does not meet the prerequisite: " + why.get() + place);
            }
            if (offering.isEnrolled(learnerId)) {
                return EnrollmentResult.of(ALREADY_ENROLLED, learnerId, learner + " is already enrolled");
            }
            if (offering.isWaitlisted(learnerId)) {
                return EnrollmentResult.of(ALREADY_WAITLISTED, learnerId, learner + " is already on the waitlist");
            }
            if (offering.hasFreeSeat()) {
                offering.enroll(learnerId);
                offerings.save(offering);
                return EnrollmentResult.of(ENROLLED, learnerId, learner + " enrolled ("
                        + offering.enrolled().size() + "/" + offering.capacity() + " seats)");
            }
            int position = offering.joinWaitlist(learnerId);
            offerings.save(offering);
            return new EnrollmentResult(WAITLISTED, learnerId,
                    learner + " is at position " + position + " on the waitlist", null, List.of(), position);
        } finally {
            lock.unlock();
        }
    }

    public EnrollmentResult drop(Long learnerId) {
        if (learnerId == null) {
            return EnrollmentResult.of(INVALID_REQUEST, null, "learner id is required");
        }
        lock.lock();
        try {
            CourseOffering offering = load();
            if (offering.drop(learnerId)) {
                LocalDate today = LocalDate.now(clock);
                Long promoted = null;
                List<Long> removed = new ArrayList<>();
                // Skip-and-remove: an ineligible head leaves the waitlist and the next learner is tried.
                while (promoted == null && offering.hasFreeSeat()) {
                    Long next = offering.pollWaitlist();
                    if (next == null) {
                        break;
                    }
                    if (learners.findById(next).map(l -> EligibilityRule.isEligible(l, today)).orElse(false)) {
                        offering.enroll(next);
                        promoted = next;
                    } else {
                        removed.add(next);
                    }
                }
                offerings.save(offering);
                String message = label(learnerId) + " dropped"
                        + (promoted != null ? "; promoted " + label(promoted) : "; no one promoted")
                        + (removed.isEmpty() ? "" : "; removed from waitlist (prerequisite no longer met): "
                        + String.join(", ", removed.stream().map(this::label).toList()));
                return new EnrollmentResult(DROPPED, learnerId, message, promoted, removed, 0);
            }
            if (offering.leaveWaitlist(learnerId)) {
                offerings.save(offering);
                return EnrollmentResult.of(LEFT_WAITLIST, learnerId, label(learnerId) + " left the waitlist");
            }
            return EnrollmentResult.of(NOT_ENROLLED, learnerId, label(learnerId) + " is not enrolled or waitlisted");
        } finally {
            lock.unlock();
        }
    }

    public OfferingSnapshot status() {
        lock.lock();
        try {
            CourseOffering offering = load();
            return new OfferingSnapshot(offering.id(), offering.capacity(), offering.enrolled(), offering.waitlist());
        } finally {
            lock.unlock();
        }
    }

    private String label(Long learnerId) {
        return learners.findById(learnerId).map(Learner::toString).orElse("#" + learnerId);
    }

    private CourseOffering load() {
        return offerings.findById(offeringId)
                .orElseThrow(() -> new IllegalStateException("offering disappeared: " + offeringId));
    }
}
