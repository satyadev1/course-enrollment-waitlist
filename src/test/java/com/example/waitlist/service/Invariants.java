package com.example.waitlist.service;

import java.util.Collections;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Invariants 1-4 from the Invariants section of docs/DESIGN.md. */
final class Invariants {

    private Invariants() {
    }

    static void check(OfferingSnapshot s) {
        assertTrue(s.enrolled().size() <= s.capacity(), "over capacity: " + s);
        assertEquals(s.enrolled().size(), new HashSet<>(s.enrolled()).size(), "duplicate enrollment: " + s);
        assertEquals(s.waitlist().size(), new HashSet<>(s.waitlist()).size(), "duplicate waitlist entry: " + s);
        assertTrue(Collections.disjoint(s.enrolled(), s.waitlist()), "learner both enrolled and waitlisted: " + s);
        if (!s.waitlist().isEmpty()) {
            assertEquals(s.capacity(), s.enrolled().size(), "free seat while learners are waiting: " + s);
        }
    }
}
