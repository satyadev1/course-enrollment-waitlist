package com.example.waitlist.repository;

import com.example.waitlist.domain.CourseOffering;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryOfferingRepository implements OfferingRepository {

    private final Map<String, CourseOffering> offerings = new ConcurrentHashMap<>();

    @Override
    public Optional<CourseOffering> findById(String id) {
        return Optional.ofNullable(offerings.get(id));
    }

    @Override
    public void save(CourseOffering offering) {
        offerings.put(offering.id(), offering);
    }
}
