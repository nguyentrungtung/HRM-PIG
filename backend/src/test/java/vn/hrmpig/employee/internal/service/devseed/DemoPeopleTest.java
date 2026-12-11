package vn.hrmpig.employee.internal.service.devseed;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;

/** The demo people generator (TASK-050 TC-09): valid for BR-07, unique ids, same every run. */
class DemoPeopleTest {

  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID UNIT = UUID.randomUUID();
  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void validator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void close() {
    factory.close();
  }

  @Test
  void generatesValidRepeatablePeople() {
    List<EmployeeRequest> first = people(new DemoPeople(42));
    List<EmployeeRequest> second = people(new DemoPeople(42));

    assertThat(first).isEqualTo(second);
    Set<String> nationalIds = new HashSet<>();
    for (EmployeeRequest person : first) {
      assertThat(validator.validate(person)).as(person.fullName()).isEmpty();
      assertThat(nationalIds.add(person.nationalId())).as(person.nationalId()).isTrue();
      assertThat(person.fullName().split(" ")).hasSizeGreaterThanOrEqualTo(3);
      assertThat(person.hireDate()).isAfter(person.dateOfBirth().plusYears(18));
      assertThat(person.education()).isNotEmpty();
      assertThat(person.companyId()).isEqualTo(COMPANY);
      assertThat(person.unitId()).isEqualTo(UNIT);
    }
    assertThat(first).anySatisfy(p -> assertThat(p.dependents()).isNotEmpty());
    assertThat(first).extracting(EmployeeRequest::gender).contains(Gender.MALE, Gender.FEMALE);
  }

  @Test
  void anotherSeedGivesOtherPeople() {
    assertThat(people(new DemoPeople(7))).isNotEqualTo(people(new DemoPeople(42)));
  }

  private static List<EmployeeRequest> people(DemoPeople generator) {
    List<EmployeeRequest> people = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      people.add(generator.next(COMPANY, UNIT, "nv" + i + "@hrm.local", "Nhân viên", null));
    }
    return people;
  }
}
