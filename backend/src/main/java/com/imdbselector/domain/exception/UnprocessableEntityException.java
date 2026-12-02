package com.imdbselector.domain.exception;

public final class UnprocessableEntityException extends DomainException {
    public UnprocessableEntityException(String message) {
        super(message);
    }
}
