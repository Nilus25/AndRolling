package com.imdbselector.domain.valueobject;

import com.imdbselector.domain.model.StreamingService;

import java.util.Objects;

public record StreamingOffer(StreamingService service, OfferType type) {
    public StreamingOffer {
        Objects.requireNonNull(service, "service must not be null");
        Objects.requireNonNull(type, "type must not be null");
    }
}
