package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One degree or course (BR-07).
 *
 * @param level e.g. "Đại học"
 * @param school school name
 * @param major field of study
 * @param graduationYear year of graduation
 */
public record EducationDto(
    @NotBlank @Size(max = 50) String level,
    @NotBlank @Size(max = 200) String school,
    @Size(max = 150) String major,
    @Min(1950) @Max(2100) Integer graduationYear) {}
