package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.Person;

import java.util.Objects;

public record CastMember(Person person, Short billingOrder) {
    public CastMember {
        Objects.requireNonNull(person, "person must not be null");
        if (billingOrder != null && billingOrder < 0) {
            throw new IllegalArgumentException("billingOrder must not be negative");
        }
    }
}
