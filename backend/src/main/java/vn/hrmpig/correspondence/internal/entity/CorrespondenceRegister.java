package vn.hrmpig.correspondence.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Annual register book for sequential incoming or outgoing correspondence numbering (BR-34/35). */
@Entity
@Table(name = "cor_register")
public class CorrespondenceRegister extends CompanyScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "direction", nullable = false, updatable = false, length = 10)
  private LetterDirection direction;

  @Column(name = "name", nullable = false, length = 100)
  private String name;

  @Column(name = "code", length = 30)
  private String code;

  @Column(name = "year", nullable = false, updatable = false)
  private int year;

  @Column(name = "current_number", nullable = false)
  private int currentNumber;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "is_default", nullable = false)
  private boolean isDefault;

  /** For JPA only. */
  protected CorrespondenceRegister() {}

  /** Creates a register for one company, direction, and year starting at {@code 0}. */
  public CorrespondenceRegister(UUID groupId, UUID companyId, RegisterSpec spec) {
    super(groupId, companyId);
    this.direction = spec.direction();
    this.name = spec.name();
    this.code = spec.code();
    this.year = spec.year();
    this.currentNumber = 0;
    this.active = true;
    this.isDefault = spec.isDefault();
  }

  /** Immutable creation specification for a register. */
  public record RegisterSpec(
      LetterDirection direction, String name, String code, int year, boolean isDefault) {}

  /**
   * Updates mutable register settings while preserving {@code direction}, {@code year}, and
   * counter.
   */
  public void update(String name, String code, boolean active, boolean isDefault) {
    this.name = name;
    this.code = code;
    this.active = active;
    this.isDefault = active && isDefault;
  }

  /** Clears default flag when another register of the same key becomes default. */
  public void clearDefault() {
    this.isDefault = false;
  }

  /** Increments and returns the next sequential number under pessimistic row lock. */
  public int nextNumber() {
    this.currentNumber += 1;
    return this.currentNumber;
  }

  /** Sets initial counter value (used only by dev/test seed fixtures before letters exist). */
  public void resetCurrentNumber(int currentNumber) {
    this.currentNumber = currentNumber;
  }

  public LetterDirection getDirection() {
    return direction;
  }

  public String getName() {
    return name;
  }

  public String getCode() {
    return code;
  }

  public int getYear() {
    return year;
  }

  public int getCurrentNumber() {
    return currentNumber;
  }

  public boolean isActive() {
    return active;
  }

  public boolean isDefault() {
    return isDefault;
  }
}
