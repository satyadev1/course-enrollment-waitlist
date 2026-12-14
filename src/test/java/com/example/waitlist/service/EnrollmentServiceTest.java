package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.repository.InMemoryLearnerRepository;
import com.example.waitlist.repository.InMemoryOfferingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static com.example.waitlist.service.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class EnrollmentServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private LearnerService learnerService;
    private EnrollmentService service;
    private long ana, ben, cal, dee, kid, nosub;

    @BeforeEach
    void setUp() {
        InMemoryLearnerRepository learners = new InMemoryLearnerRepository();
        InMemoryOfferingRepository offerings = new InMemoryOfferingRepository();
        offerings.save(new CourseOffering("course-1", "Intro to Java", 2));
        learnerService = new LearnerService(learners, CLOCK);
        service = new EnrollmentService(offerings, learners, "course-1", CLOCK);
        ana = learner("Ana", 20, true);
        ben = learner("Ben", 30, true);
        cal = learner("Cal", 19, true);
        dee = learner("Dee", 25, true);
        kid = learner("Kid", 17, true);
        nosub = learner("Nosub", 40, false);
    }

    /** Registers a learner whose birthday is today, so their age is exactly {@code age}. */
    private long learner(String name, int age, boolean subscription) {
        return learnerService.register(name, TODAY.minusYears(age), subscription).learnerId();
    }

    private void lapse(long id) {
        learnerService.setSubscription(id, false);
    }

    private EnrollmentResult enroll(Long id) {
        EnrollmentResult result = service.enroll(id);
        Invariants.check(service.status());
        return result;
    }

    private EnrollmentResult drop(Long id) {
        EnrollmentResult result = service.drop(id);
        Invariants.check(service.status());
        return result;
    }

    private void enrollAll(long... ids) {
        for (long id : ids) {
            enroll(id);
        }
    }

    // ---- enroll ----

    @Test
    void enrollsWhileSeatsRemain() {
        EnrollmentResult r = enroll(ana);

        assertEquals(ENROLLED, r.outcome());
        assertEquals(List.of(ana), service.status().enrolled());
    }

    @Test
    void waitlistsWhenFull() {
        enrollAll(ana, ben);

        EnrollmentResult r = enroll(cal);

        assertEquals(WAITLISTED, r.outcome());
        assertEquals(1, r.waitlistPosition());
        assertEquals(List.of(cal), service.status().waitlist());
    }

    @Test
    void duplicateEnrollWhileEnrolled() {
        enroll(ana);
        OfferingSnapshot before = service.status();

        EnrollmentResult r = enroll(ana);

        assertEquals(ALREADY_ENROLLED, r.outcome());
        assertEquals(before, service.status());
    }

    @Test
    void duplicateEnrollWhileWaitlisted() {
        enrollAll(ana, ben, cal);
        OfferingSnapshot before = service.status();

        EnrollmentResult r = enroll(cal);

        assertEquals(ALREADY_WAITLISTED, r.outcome());
        assertEquals(before, service.status());
    }

    @Test
    void underageRejected() {
        EnrollmentResult r = enroll(kid);

        assertEquals(PREREQUISITE_NOT_MET, r.outcome());
        assertTrue(r.message().contains("18 or older"), r.message());
        assertEquals(List.of(), service.status().enrolled());
        assertEquals(List.of(), service.status().waitlist());
    }

    @Test
    void eighteenTodayCanEnroll() {
        long eve = learner("Eve", 18, true);

        assertEquals(ENROLLED, enroll(eve).outcome());
    }

    @Test
    void noSubscriptionRejected() {
        OfferingSnapshot before = service.status();

        EnrollmentResult r = enroll(nosub);

        assertEquals(PREREQUISITE_NOT_MET, r.outcome());
        assertTrue(r.message().contains("no active subscription"), r.message());
        assertEquals(before, service.status());
    }

    @Test
    void ineligibleNeverJoinsWaitlist() {
        enrollAll(ana, ben);

        EnrollmentResult r = enroll(kid);

        assertEquals(PREREQUISITE_NOT_MET, r.outcome());
        assertEquals(List.of(), service.status().waitlist());
    }

    @Test
    void invalidIds() {
        enroll(ana);
        OfferingSnapshot before = service.status();

        assertEquals(INVALID_REQUEST, enroll(null).outcome());
        assertEquals(UNKNOWN_LEARNER, enroll(999L).outcome());
        assertEquals(before, service.status());
    }

    @Test
    void enrolledLearnerWhoLostSubscriptionGetsPrerequisiteNotMet() {
        enroll(ana);
        lapse(ana);
        OfferingSnapshot before = service.status();

        EnrollmentResult r = enroll(ana);

        assertEquals(PREREQUISITE_NOT_MET, r.outcome());
        assertEquals(before, service.status()); // keeps the seat
    }

    @Test
    void waitlistedLearnerWhoLostSubscriptionGetsPrerequisiteNotMet() {
        enrollAll(ana, ben, cal);
        lapse(cal);

        EnrollmentResult r = enroll(cal);

        assertEquals(PREREQUISITE_NOT_MET, r.outcome());
        assertTrue(r.message().contains("removed if still ineligible when they reach the front"), r.message());
        assertEquals(List.of(cal), service.status().waitlist()); // stays queued for now
    }

    @Test
    void lapsedLearnerBehindAnEligibleOneStaysQueued() {
        enrollAll(ana, ben, cal, dee);
        lapse(dee);

        EnrollmentResult r = drop(ana);

        assertEquals(cal, r.promotedLearnerId());
        assertEquals(List.of(), r.removedFromWaitlist());
        assertEquals(List.of(dee), service.status().waitlist()); // not at the front yet, so not removed
    }

    @Test
    void messagesShowNameAndId() {
        long mary = learnerService.register("Mary Jane", LocalDate.of(2000, 1, 1), true).learnerId();

        assertEquals("Mary Jane (#" + mary + ") enrolled (1/2 seats)", enroll(mary).message());
    }

    // ---- drop and promotion ----

    @Test
    void dropPromotesEarliestWaitlisted() {
        enrollAll(ana, ben, cal, dee);

        EnrollmentResult r = drop(ana);

        assertEquals(DROPPED, r.outcome());
        assertEquals(cal, r.promotedLearnerId());
        assertEquals(List.of(ben, cal), service.status().enrolled());
        assertEquals(List.of(dee), service.status().waitlist());
    }

    @Test
    void promotionIsFifoAcrossDrops() {
        enrollAll(ana, ben, cal, dee);

        assertEquals(cal, drop(ana).promotedLearnerId());
        assertEquals(dee, drop(ben).promotedLearnerId());
        assertEquals(List.of(cal, dee), service.status().enrolled());
        assertEquals(List.of(), service.status().waitlist());
    }

    @Test
    void ineligibleHeadIsSkippedAndRemoved() {
        enrollAll(ana, ben, cal, dee);
        lapse(cal); // subscription cancelled while waiting

        EnrollmentResult r = drop(ana);

        assertEquals(dee, r.promotedLearnerId());
        assertEquals(List.of(cal), r.removedFromWaitlist());
        assertEquals(List.of(ben, dee), service.status().enrolled());
        assertEquals(List.of(), service.status().waitlist());
    }

    @Test
    void allWaitingIneligibleLeavesSeatOpen() {
        enrollAll(ana, ben, cal);
        lapse(cal);

        EnrollmentResult r = drop(ana);

        assertNull(r.promotedLearnerId());
        assertEquals(List.of(cal), r.removedFromWaitlist());
        assertEquals(List.of(ben), service.status().enrolled());
        assertEquals(List.of(), service.status().waitlist());
        assertEquals(ENROLLED, enroll(dee).outcome());
    }

    @Test
    void removedLearnerCanRejoinAtBack() {
        enrollAll(ana, ben, cal, dee);
        lapse(cal);
        drop(ana); // cal removed, dee promoted; offering full again
        learnerService.setSubscription(cal, true);
        long eve = learner("Eve", 22, true);
        enroll(eve);

        EnrollmentResult r = enroll(cal);

        assertEquals(WAITLISTED, r.outcome());
        assertEquals(2, r.waitlistPosition());
        assertEquals(List.of(eve, cal), service.status().waitlist());
    }

    @Test
    void repeatedDropIsNotEnrolled() {
        enroll(ana);
        assertEquals(DROPPED, drop(ana).outcome());
        OfferingSnapshot before = service.status();

        EnrollmentResult r = drop(ana);

        assertEquals(NOT_ENROLLED, r.outcome());
        assertEquals(before, service.status());
    }

    @Test
    void dropOfUnknownOrInvalid() {
        enroll(ana);
        OfferingSnapshot before = service.status();

        assertEquals(NOT_ENROLLED, drop(999L).outcome());
        assertEquals(INVALID_REQUEST, drop(null).outcome());
        assertEquals(before, service.status());
    }

    @Test
    void waitlistedLearnerLeaves() {
        enrollAll(ana, ben, cal, dee);

        EnrollmentResult r = drop(cal);

        assertEquals(LEFT_WAITLIST, r.outcome());
        assertNull(r.promotedLearnerId());
        assertEquals(List.of(ana, ben), service.status().enrolled());
        assertEquals(List.of(dee), service.status().waitlist());
    }
}
