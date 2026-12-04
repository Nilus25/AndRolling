package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.Person;

import java.util.Objects;

public record CrewMember(Person person, CrewJob job) {
    public CrewMember {
        Objects.requireNonNull(person, "person must not be null");
        Objects.requireNonNull(job, "job must not be null");
    }
}
