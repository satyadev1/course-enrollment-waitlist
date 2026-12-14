package com.example.waitlist.repository;

import com.example.waitlist.domain.Learner;

import java.util.Optional;

public interface LearnerRepository {

    Optional<Learner> findById(Long id);

    /** Stores the learner, first giving it the next id (1, 2, 3...) if it has none, like a database sequence. */
    Learner save(Learner learner);
}
