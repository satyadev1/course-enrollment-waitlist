package com.example.waitlist.cli;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainTest {

    private static final Clock CLOCK = Clock.fixed(
            LocalDate.of(2026, 12, 14).atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private static String run(String script) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Main.run(new BufferedReader(new StringReader(script)), new PrintStream(out, true, UTF_8), 2, CLOCK);
        return out.toString(UTF_8);
    }

    @Test
    void scriptedSession() throws IOException {
        String out = run("""
                learner Ana Lopez 2000-01-01 yes
                learner Ben 1990-05-05 yes
                learner Cal 2001-02-02 yes
                enroll 1
                enroll 2
                enroll 3
                drop 1
                status
                quit
                """);

        assertTrue(out.contains("SAVED: registered Ana Lopez (#1)"), out);
        assertTrue(out.contains("ENROLLED: Ana Lopez (#1) enrolled"), out);
        assertTrue(out.contains("WAITLISTED: Cal (#3) is at position 1"), out);
        assertTrue(out.contains("DROPPED: Ana Lopez (#1) dropped; promoted Cal (#3)"), out);
        assertTrue(out.contains("enrolled [Ben (#2), Cal (#3)] | waitlist []"), out);
    }

    @Test
    void subscriptionCommandChangesEligibility() throws IOException {
        String out = run("""
                learner Ana 2000-01-01 yes
                subscription 1 no
                enroll 1
                """);

        assertTrue(out.contains("SAVED: Ana (#1) subscription set to no"), out);
        assertTrue(out.contains("PREREQUISITE_NOT_MET: Ana (#1)"), out);
    }

    @Test
    void badInputIsReported() throws IOException {
        String out = run("""
                learner Bob 2000-13-01 yes
                learner Bob 2099-01-01 yes
                learner Bob
                enroll abc
                enroll
                fly away
                enroll 1
                status
                """);

        long problems = out.lines().filter(l -> l.startsWith("usage:") || l.startsWith("error:")).count();
        assertEquals(5, problems, out);
        assertTrue(out.contains("INVALID_LEARNER: date of birth 2099-01-01 is in the future"), out);
        assertTrue(out.contains("UNKNOWN_LEARNER"), out); // nothing was saved by the bad lines
        assertTrue(out.contains("enrolled [] | waitlist []"), out);
    }
}
