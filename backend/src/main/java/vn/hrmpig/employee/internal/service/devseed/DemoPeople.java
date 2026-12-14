package vn.hrmpig.employee.internal.service.devseed;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.DependentDto;
import vn.hrmpig.employee.internal.dto.EducationDto;
import vn.hrmpig.employee.internal.dto.EmergencyContactDto;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;

/**
 * Made-up Vietnamese employees for the demo data (TASK-050), valid for BR-07. A fixed seed gives
 * the same people on every run. Not for secrets: {@link Random} is fine for fake names and numbers.
 */
final class DemoPeople {

  private static final List<String> FAMILY_NAMES =
      List.of(
          "Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Huỳnh", "Phan", "Vũ", "Võ", "Đặng", "Bùi", "Đỗ",
          "Hồ", "Ngô", "Dương", "Lý");
  private static final List<String> MALE_MIDDLE =
      List.of("Văn", "Đức", "Minh", "Quang", "Hữu", "Thành", "Công", "Xuân");
  private static final List<String> FEMALE_MIDDLE =
      List.of("Thị", "Ngọc", "Thu", "Thanh", "Minh", "Phương", "Bích", "Hồng");
  private static final List<String> MALE_GIVEN =
      List.of(
          "An", "Bình", "Cường", "Dũng", "Hải", "Hiếu", "Hùng", "Khánh", "Long", "Nam", "Phúc",
          "Quân", "Sơn", "Tuấn", "Việt", "Thắng");
  private static final List<String> FEMALE_GIVEN =
      List.of(
          "Anh", "Chi", "Dung", "Giang", "Hà", "Hạnh", "Hoa", "Hương", "Lan", "Linh", "Mai", "Ngân",
          "Nhung", "Thảo", "Trang", "Yến");

  /** Province codes of the CCCD: Hà Nội, Bắc Giang, Bắc Ninh, Hải Dương, Hải Phòng, TP.HCM. */
  private static final List<String> PROVINCES = List.of("001", "024", "027", "030", "031", "079");

  private static final List<String> STREETS =
      List.of("Lê Lợi", "Trần Hưng Đạo", "Nguyễn Trãi", "Hai Bà Trưng", "Lý Thường Kiệt");
  private static final List<String> CITIES =
      List.of("Hà Nội", "Bắc Ninh", "Hải Phòng", "Bắc Giang", "TP. Hồ Chí Minh");
  private static final List<String> BANKS =
      List.of("Vietcombank", "VietinBank", "BIDV", "Techcombank", "MB Bank", "ACB");
  private static final List<String> SCHOOLS =
      List.of(
          "Học viện Nông nghiệp Việt Nam",
          "ĐH Kinh tế Quốc dân",
          "ĐH Bách khoa Hà Nội",
          "ĐH Nông Lâm TP.HCM",
          "ĐH Thương mại");
  private static final List<String> MAJORS =
      List.of(
          "Chăn nuôi",
          "Thú y",
          "Kế toán",
          "Quản trị kinh doanh",
          "Công nghệ thực phẩm",
          "Nhân lực");
  private static final List<String> LEVELS = List.of("Đại học", "Cao đẳng", "Trung cấp");
  private static final List<String> RELATIVES = List.of("Bố", "Mẹ", "Anh trai", "Chị gái");
  private static final List<String> PHONE_PREFIXES = List.of("09", "03", "08", "07");

  private static final LocalDate FIRST_HIRE = LocalDate.of(2015, 1, 1);
  private static final int HIRE_SPAN_DAYS = 3650;
  private static final int LAST_CHILD_YEAR = 2024;

  private final Random random;
  private final Set<String> nationalIds = new HashSet<>();

  DemoPeople(long seed) {
    this.random = new Random(seed); // NOPMD - fake demo data, not a secret
  }

  /**
   * The next person.
   *
   * @param companyId company of the record
   * @param unitId unit of that company
   * @param email e-mail, unique in the group
   * @param jobTitle job title
   * @param managerId direct manager, or {@code null}
   * @return a request that passes BR-07
   */
  EmployeeRequest next(UUID companyId, UUID unitId, String email, String jobTitle, UUID managerId) {
    final boolean male = random.nextBoolean();
    final String family = pick(FAMILY_NAMES);
    final LocalDate born = date(1975 + random.nextInt(26));
    LocalDate hired = FIRST_HIRE.plusDays(random.nextInt(HIRE_SPAN_DAYS));
    if (!hired.isAfter(born.plusYears(20))) {
      hired = born.plusYears(20).plusDays(1 + random.nextInt(365));
    }
    return new EmployeeRequest(
        companyId,
        unitId,
        family + " " + given(male),
        born,
        male ? Gender.MALE : Gender.FEMALE,
        nationalId(male, born),
        phone(),
        email,
        hired,
        jobTitle,
        null,
        managerId,
        "Số %d %s, %s".formatted(1 + random.nextInt(200), pick(STREETS), pick(CITIES)),
        "8" + digits(9),
        digits(10),
        digits(10 + random.nextInt(5)),
        pick(BANKS),
        new EmergencyContactDto(
            pick(FAMILY_NAMES) + " " + given(random.nextBoolean()), pick(RELATIVES), phone()),
        dependents(family, born),
        education(born),
        null,
        null);
  }

  private String given(boolean male) {
    return male
        ? pick(MALE_MIDDLE) + " " + pick(MALE_GIVEN)
        : pick(FEMALE_MIDDLE) + " " + pick(FEMALE_GIVEN);
  }

  /** CCCD: province, century + gender digit, two-digit year, six digits (unique in this run). */
  private String nationalId(boolean male, LocalDate born) {
    int centuryGender = (born.getYear() >= 2000 ? 2 : 0) + (male ? 0 : 1);
    String id;
    do {
      id = pick(PROVINCES) + centuryGender + "%02d".formatted(born.getYear() % 100) + digits(6);
    } while (!nationalIds.add(id));
    return id;
  }

  private List<DependentDto> dependents(String family, LocalDate parentBorn) {
    List<DependentDto> children = new ArrayList<>();
    int count = random.nextInt(3);
    for (int i = 0; i < count; i++) {
      int year = parentBorn.getYear() + 24 + random.nextInt(12);
      if (year > LAST_CHILD_YEAR) {
        break;
      }
      children.add(
          new DependentDto(
              family + " " + given(random.nextBoolean()),
              "Con",
              date(year),
              random.nextBoolean() ? "8" + digits(9) : null));
    }
    return children;
  }

  private List<EducationDto> education(LocalDate born) {
    List<EducationDto> degrees = new ArrayList<>();
    degrees.add(new EducationDto(pick(LEVELS), pick(SCHOOLS), pick(MAJORS), born.getYear() + 22));
    if (random.nextInt(4) == 0 && born.getYear() + 27 <= LAST_CHILD_YEAR) {
      degrees.add(new EducationDto("Thạc sĩ", pick(SCHOOLS), pick(MAJORS), born.getYear() + 27));
    }
    return degrees;
  }

  private String phone() {
    return pick(PHONE_PREFIXES) + digits(8);
  }

  private String digits(int count) {
    StringBuilder digits = new StringBuilder(count);
    for (int i = 0; i < count; i++) {
      digits.append(random.nextInt(10));
    }
    return digits.toString();
  }

  private LocalDate date(int year) {
    return LocalDate.of(year, 1 + random.nextInt(12), 1 + random.nextInt(28));
  }

  private String pick(List<String> values) {
    return values.get(random.nextInt(values.size()));
  }
}
