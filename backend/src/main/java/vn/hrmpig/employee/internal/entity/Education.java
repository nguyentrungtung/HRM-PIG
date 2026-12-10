package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Objects;

/** One degree or course. */
@Embeddable
public class Education {

  @Column(name = "level", nullable = false)
  private String level;

  @Column(name = "school", nullable = false)
  private String school;

  @Column(name = "major")
  private String major;

  @Column(name = "graduation_year")
  private Integer graduationYear;

  /** For JPA only. */
  protected Education() {}

  /**
   * Creates the entry.
   *
   * @param level level, e.g. "Đại học"
   * @param school school
   * @param major field of study
   * @param graduationYear year of graduation
   */
  public Education(String level, String school, String major, Integer graduationYear) {
    this.level = level;
    this.school = school;
    this.major = major;
    this.graduationYear = graduationYear;
  }

  public String getLevel() {
    return level;
  }

  public String getSchool() {
    return school;
  }

  public String getMajor() {
    return major;
  }

  public Integer getGraduationYear() {
    return graduationYear;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Education e
        && Objects.equals(level, e.level)
        && Objects.equals(school, e.school)
        && Objects.equals(major, e.major)
        && Objects.equals(graduationYear, e.graduationYear);
  }

  @Override
  public int hashCode() {
    return Objects.hash(level, school, major, graduationYear);
  }
}
