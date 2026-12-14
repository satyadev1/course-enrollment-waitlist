package com.example.waitlist.repository;

import com.example.waitlist.domain.CourseOffering;

import java.util.Optional;

public interface OfferingRepository {

    Optional<CourseOffering> findById(String id);

    void save(CourseOffering offering);
}
