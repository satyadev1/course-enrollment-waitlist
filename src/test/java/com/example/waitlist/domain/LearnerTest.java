package com.example.waitlist.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class LearnerTest {

    @Test
    void ageIsWorkedOutFromDateOfBirth() {
        Learner ana = new Learner("Ana", LocalDate.of(2000, 6, 15), true);

        assertEquals(26, ana.getAge(LocalDate.of(2026, 12, 14)));
        assertEquals(25, ana.getAge(LocalDate.of(2026, 6, 14)));
        assertEquals(26, ana.getAge(LocalDate.of(2026, 6, 15)));
    }

    @Test
    void entityRefusesBadData() {
        assertThrows(IllegalArgumentException.class, () -> new Learner(" ", LocalDate.of(2000, 1, 1), true));
        assertThrows(IllegalArgumentException.class, () -> new Learner("Ana", null, true));
        Learner ana = new Learner("Ana", LocalDate.of(2000, 1, 1), true);
        assertThrows(IllegalArgumentException.class, () -> ana.setName(null));
    }

    @Test
    void equalityIsByIdOnly() {
        Learner a = new Learner("Ana", LocalDate.of(2000, 1, 1), true);
        Learner b = new Learner("Ana", LocalDate.of(2000, 1, 1), true);
        assertNotEquals(a, b); // unsaved: no id yet

        a.setId(1L);
        b.setId(2L);
        assertNotEquals(a, b); // same name, different learners

        Learner sameAsA = new Learner("Ana Renamed", LocalDate.of(1999, 1, 1), false);
        sameAsA.setId(1L);
        assertEquals(a, sameAsA);
        assertEquals(a.hashCode(), sameAsA.hashCode());
    }

    @Test
    void toStringShowsNameAndId() {
        Learner ana = new Learner("Ana Lopez", LocalDate.of(2000, 1, 1), true);
        ana.setId(7L);

        assertEquals("Ana Lopez (#7)", ana.toString());
    }
}
