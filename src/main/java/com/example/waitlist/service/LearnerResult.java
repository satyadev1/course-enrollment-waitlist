package com.example.waitlist.service;

/** What happened to a register or update request. learnerId is null when nothing was saved. */
public record LearnerResult(Outcome outcome, Long learnerId, String message) {
}
