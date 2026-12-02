package com.imdbselector.domain.exception;

public abstract sealed class DomainException extends RuntimeException
        permits DuplicateResourceException,
                ResourceNotFoundException,
                NoMatchingMediaException,
                InvalidCsvException,
                InvalidQueryException,
                UnauthorizedException,
                ForbiddenException,
                UnprocessableEntityException {

    protected DomainException(String message) {
        super(message);
    }
}
