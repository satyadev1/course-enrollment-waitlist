package com.example.waitlist.domain;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * One run of a course: a fixed number of seats plus a FIFO waitlist, both holding learner ids.
 * Not thread-safe as a whole: each call is safe, but enrolling spans several calls, so
 * EnrollmentService runs every operation under one lock.
 */
public final class CourseOffering {

    private final String id;
    private final String title;
    private final int capacity;
    private final Set<Long> enrolled = new LinkedHashSet<>();
    private final Queue<Long> waitlist = new ConcurrentLinkedQueue<>();

    public CourseOffering(String id, String title, int capacity) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("offering id is required");
        }
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1: " + capacity);
        }
        this.id = id;
        this.title = title;
        this.capacity = capacity;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public int capacity() {
        return capacity;
    }

    public boolean hasFreeSeat() {
        return enrolled.size() < capacity;
    }

    public boolean isEnrolled(Long learnerId) {
        return enrolled.contains(learnerId);
    }

    // shortcut: Queue.contains is O(n); fine for course-sized waitlists, add a Set index if they grow large
    public boolean isWaitlisted(Long learnerId) {
        return waitlist.contains(learnerId);
    }

    public void enroll(Long learnerId) {
        if (!hasFreeSeat()) {
            throw new IllegalStateException("no free seat for #" + learnerId);
        }
        if (isWaitlisted(learnerId) || !enrolled.add(learnerId)) {
            throw new IllegalStateException("#" + learnerId + " is already enrolled or waitlisted");
        }
    }

    public boolean drop(Long learnerId) {
        return enrolled.remove(learnerId);
    }

    /** Returns the learner's 1-based position. */
    public int joinWaitlist(Long learnerId) {
        if (hasFreeSeat()) {
            throw new IllegalStateException("seats are free; enroll #" + learnerId + " instead");
        }
        if (isEnrolled(learnerId) || isWaitlisted(learnerId)) {
            throw new IllegalStateException("#" + learnerId + " is already enrolled or waitlisted");
        }
        waitlist.add(learnerId);
        return waitlist.size(); // O(n) for ConcurrentLinkedQueue; fine at course size
    }

    public boolean leaveWaitlist(Long learnerId) {
        return waitlist.remove(learnerId);
    }

    /** Removes and returns the head of the waitlist, or null when it is empty. */
    public Long pollWaitlist() {
        return waitlist.poll();
    }

    public List<Long> enrolled() {
        return List.copyOf(enrolled);
    }

    public List<Long> waitlist() {
        return List.copyOf(waitlist);
    }
}
