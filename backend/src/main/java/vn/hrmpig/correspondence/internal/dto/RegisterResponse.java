package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;
import vn.hrmpig.correspondence.LetterDirection;

/** Register view returned by API endpoints. */
public record RegisterResponse(
    UUID id,
    LetterDirection direction,
    String name,
    String code,
    int year,
    int currentNumber,
    boolean active,
    boolean isDefault,
    long version) {}
