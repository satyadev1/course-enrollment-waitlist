package com.example.waitlist.domain;

import java.time.LocalDate;
import java.time.Period;

/**
 * A learner, modelled like a Hibernate entity: {@code id} is null until the repository saves it, then 1, 2, 3...
 * The id is the unique key; the name is for display and may repeat.
 * Mutable, so every getter and setter is synchronized.
 */
public class Learner {

    private Long id;
    private String name;
    private LocalDate dateOfBirth;
    private boolean hasSubscription;

    public Learner(String name, LocalDate dateOfBirth, boolean hasSubscription) {
        setName(name);
        setDateOfBirth(dateOfBirth);
        this.hasSubscription = hasSubscription;
    }

    public synchronized Long getId() {
        return id;
    }

    public synchronized void setId(Long id) {
        this.id = id;
    }

    public synchronized String getName() {
        return name;
    }

    public synchronized void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        this.name = name;
    }

    public synchronized LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public synchronized void setDateOfBirth(LocalDate dateOfBirth) {
        if (dateOfBirth == null) {
            throw new IllegalArgumentException("date of birth is required");
        }
        this.dateOfBirth = dateOfBirth;
    }

    public synchronized boolean hasSubscription() {
        return hasSubscription;
    }

    public synchronized void setHasSubscription(boolean hasSubscription) {
        this.hasSubscription = hasSubscription;
    }

    /** Worked out from the date of birth, never stored (like a JPA {@code @Transient} getter). */
    public synchronized int getAge(LocalDate today) {
        return Period.between(dateOfBirth, today).getYears();
    }

    /** Same learner = same id. Name and subscription can change, so they are not part of equality. */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Learner other)) {
            return false;
        }
        Long myId = getId();
        return myId != null && myId.equals(other.getId());
    }

    // Constant, so the hash doesn't change when the repository assigns the id (Hibernate convention).
    @Override
    public int hashCode() {
        return Learner.class.hashCode();
    }

    @Override
    public synchronized String toString() {
        return name + " (#" + id + ")";
    }
}
