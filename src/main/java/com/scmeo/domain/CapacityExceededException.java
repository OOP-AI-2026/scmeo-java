// CapacityExceededException.java
package com.scmeo.domain;

public class CapacityExceededException extends DomainException {
    public CapacityExceededException(String message) {
        super(message);
    }
}
