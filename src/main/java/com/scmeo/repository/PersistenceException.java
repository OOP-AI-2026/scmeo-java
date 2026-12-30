package com.scmeo.repository;

import com.scmeo.domain.DomainException;

public class PersistenceException extends DomainException {
    public PersistenceException(String message, Throwable cause) {
        super(message + (cause != null ? " (" + cause.getMessage() + ")" : ""));
        initCause(cause);
    }

    public PersistenceException(String message) {
        super(message);
    }
}
