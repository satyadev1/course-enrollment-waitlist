package com.example.waitlist.service;

import java.util.List;

public record OfferingSnapshot(String offeringId, int capacity, List<Long> enrolled, List<Long> waitlist) {
}
