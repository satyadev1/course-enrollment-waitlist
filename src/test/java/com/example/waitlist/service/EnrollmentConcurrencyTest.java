package com.example.waitlist.service;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.Learner;
import com.example.waitlist.repository.InMemoryLearnerRepository;
import com.example.waitlist.repository.InMemoryOfferingRepository;
import org.junit.jupiter.api.RepeatedTest;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.example.waitlist.service.Outcome.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EnrollmentConcurrencyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private final InMemoryLearnerRepository learners = new InMemoryLearnerRepository();

    private EnrollmentService serviceWithCapacity(int capacity) {
        InMemoryOfferingRepository offerings = new InMemoryOfferingRepository();
        offerings.save(new CourseOffering("course-1", "Intro to Java", capacity));
        return new EnrollmentService(offerings, learners, "course-1", CLOCK);
    }

    private long eligible(String name) {
        return learners.save(new Learner(name, LocalDate.of(2000, 1, 1), true)).getId();
    }

    /** Starts every task at the same moment and waits for all results; a task that throws fails the test. */
    private static List<EnrollmentResult> runTogether(List<Callable<EnrollmentResult>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<EnrollmentResult>> futures = new ArrayList<>();
            for (Callable<EnrollmentResult> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }
            ready.await(10, TimeUnit.SECONDS);
            start.countDown();
            List<EnrollmentResult> results = new ArrayList<>();
            for (Future<EnrollmentResult> f : futures) {
                results.add(f.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private static long count(List<EnrollmentResult> results, Outcome outcome) {
        return results.stream().filter(r -> r.outcome() == outcome).count();
    }

    @RepeatedTest(20)
    void manyLearnersRaceForSeats() throws Exception {
        EnrollmentService service = serviceWithCapacity(5);
        List<Callable<EnrollmentResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            long id = eligible("L" + i);
            tasks.add(() -> service.enroll(id));
        }

        List<EnrollmentResult> results = runTogether(tasks);

        assertEquals(5, count(results, ENROLLED));
        assertEquals(45, count(results, WAITLISTED));
        OfferingSnapshot s = service.status();
        assertEquals(5, s.enrolled().size());
        assertEquals(45, s.waitlist().size());
        Invariants.check(s);
    }

    @RepeatedTest(20)
    void sameLearnerRacesWithItself() throws Exception {
        EnrollmentService service = serviceWithCapacity(2);
        long ana = eligible("Ana");
        List<Callable<EnrollmentResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> service.enroll(ana));
        }

        List<EnrollmentResult> results = runTogether(tasks);

        assertEquals(1, count(results, ENROLLED));
        assertEquals(19, count(results, ALREADY_ENROLLED));
        assertEquals(List.of(ana), service.status().enrolled());
        Invariants.check(service.status());
    }

    @RepeatedTest(20)
    void dropsAndEnrollsInterleave() throws Exception {
        EnrollmentService service = serviceWithCapacity(5);
        List<Long> enrolled = new ArrayList<>();
        List<Long> waiting = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            enrolled.add(eligible("E" + i));
            service.enroll(enrolled.get(i));
        }
        for (int i = 0; i < 10; i++) {
            waiting.add(eligible("W" + i));
            service.enroll(waiting.get(i));
        }
        List<Callable<EnrollmentResult>> tasks = new ArrayList<>();
        for (long id : enrolled) {
            tasks.add(() -> service.drop(id));
        }
        for (int i = 0; i < 10; i++) {
            long id = eligible("N" + i);
            tasks.add(() -> service.enroll(id));
        }

        List<EnrollmentResult> results = runTogether(tasks);

        assertEquals(5, count(results, DROPPED));
        assertEquals(10, count(results, WAITLISTED));
        OfferingSnapshot s = service.status();
        // Every freed seat goes to the head of the queue, and the first 5 waiting were ahead of every new learner.
        assertEquals(Set.copyOf(waiting.subList(0, 5)), new HashSet<>(s.enrolled()));
        assertEquals(15, s.waitlist().size());
        Invariants.check(s);
    }
}
