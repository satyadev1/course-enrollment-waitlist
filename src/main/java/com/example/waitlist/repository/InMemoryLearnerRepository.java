package com.example.waitlist.repository;

import com.example.waitlist.domain.Learner;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public class InMemoryLearnerRepository implements LearnerRepository {

    private final Map<Long, Learner> learners = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    @Override
    public Optional<Learner> findById(Long id) {
        return id == null ? Optional.empty() : Optional.ofNullable(learners.get(id));
    }

    // synchronized so two threads saving the same new learner can't both give it an id
    @Override
    public synchronized Learner save(Learner learner) {
        if (learner.getId() == null) {
            learner.setId(sequence.incrementAndGet());
        }
        learners.put(learner.getId(), learner);
        return learner;
    }
}
