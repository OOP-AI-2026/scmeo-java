// InvalidStateTransitionException.java
package com.scmeo.domain;

public class InvalidStateTransitionException extends DomainException {
    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
