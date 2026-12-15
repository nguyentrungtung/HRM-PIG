package vn.hrmpig.attendance.internal.service.punch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.internal.service.punch.WiseEyeMatrixParser.MachineTotals;
import vn.hrmpig.attendance.internal.service.punch.WiseEyeMatrixParser.WiseEyeSheet;
import vn.hrmpig.shared.BusinessException;

/** Reads Wise Eye On 39 "BẢNG THỐNG KÊ CHẤM CÔNG" exports (TASK-036 AC7, AC8). */
class WiseEyeMatrixParserTest {

  private static WiseEyeSheet parse(byte[] bytes) {
    return WiseEyeMatrixParser.parse(new ByteArrayInputStream(bytes));
  }

  @Test
  void readsEveryTimeCellOfNovemberAndSkipsOffAbsentEmptyAndUnitRows() {
    String[] in = {"Off", "V", "08:50", "", "13:46", "17:42"};
    String[] out = {null, null, "15:45", "17:50", "17:30", ""};
    byte[] file =
        new WiseEyeWorkbook(YearMonth.of(2026, 11))
            .unit("Phòng Mẫu")
            .employee(
                1,
                "00901",
                "Nhân viên A",
                in,
                out,
                14.05,
                0,
                112.24,
                0,
                13,
                1544,
                2,
                108,
                10.83,
                0,
                0,
                3,
                0,
                0,
                0)
            .bytes();

    WiseEyeSheet sheet = parse(file);

    assertThat(sheet.from()).isEqualTo(LocalDate.of(2026, 11, 1));
    assertThat(sheet.to()).isEqualTo(LocalDate.of(2026, 11, 30));
    assertThat(sheet.punches())
        .extracting(TimekeeperFileParser.ParsedRow::timestamp)
        .containsExactlyInAnyOrder(
            LocalDateTime.of(2026, 11, 3, 8, 50),
            LocalDateTime.of(2026, 11, 3, 15, 45),
            LocalDateTime.of(2026, 11, 4, 17, 50),
            LocalDateTime.of(2026, 11, 5, 13, 46),
            LocalDateTime.of(2026, 11, 5, 17, 30),
            LocalDateTime.of(2026, 11, 6, 17, 42));
    assertThat(sheet.punches()).allSatisfy(p -> assertThat(p.attendanceCode()).isEqualTo("00901"));
    assertThat(sheet.punches()).allSatisfy(p -> assertThat(p.error()).isNull());
  }

  @Test
  void readsAll31DaysAndTheMachineTotalsOfOctober() {
    String[] in = new String[31];
    String[] out = new String[31];
    in[30] = "08:41";
    out[30] = "17:33";
    byte[] file =
        new WiseEyeWorkbook(YearMonth.of(2026, 10))
            .unit("Kho")
            .employee(
                1,
                "00902",
                "Nhân viên B",
                in,
                out,
                16.9,
                0,
                135.13,
                0,
                12,
                1516,
                4,
                453,
                18.09,
                0,
                0,
                0,
                1,
                0,
                2)
            .bytes();

    WiseEyeSheet sheet = parse(file);

    assertThat(sheet.punches())
        .extracting(TimekeeperFileParser.ParsedRow::timestamp)
        .containsExactly(
            LocalDateTime.of(2026, 10, 31, 8, 41), LocalDateTime.of(2026, 10, 31, 17, 33));
    MachineTotals totals = sheet.totals().get(0);
    assertThat(totals.attendanceCode()).isEqualTo("00902");
    assertThat(totals.employeeName()).isEqualTo("Nhân viên B");
    assertThat(totals.unit()).isEqualTo("Kho");
    assertThat(totals.values())
        .containsEntry("workDaysNormal", new BigDecimal("16.9"))
        .containsEntry("lateCount", new BigDecimal("12"))
        .containsEntry("lateMinutes", new BigDecimal("1516"))
        .containsEntry("earlyCount", new BigDecimal("4"))
        .containsEntry("earlyMinutes", new BigDecimal("453"))
        .containsEntry("overtime1", new BigDecimal("18.09"))
        .containsEntry("sickDays", new BigDecimal("1"))
        .containsEntry("personalPaidDays", new BigDecimal("2"));
  }

  @Test
  void keepsLeadingZerosOfCodesAndReadsSeveralEmployees() {
    byte[] file =
        new WiseEyeWorkbook(YearMonth.of(2026, 9))
            .unit("A")
            .employee(1, "00003", "X", new String[] {"08:19"}, new String[] {"17:17"})
            .unit("B")
            .employee(1, "00055", "Y", new String[] {"07:41"}, new String[] {"17:00"})
            .bytes();

    WiseEyeSheet sheet = parse(file);

    assertThat(sheet.punches())
        .extracting(TimekeeperFileParser.ParsedRow::attendanceCode)
        .containsExactly("00003", "00003", "00055", "00055");
    assertThat(sheet.totals()).extracting(MachineTotals::unit).containsExactly("A", "B");
  }

  @Test
  void flagsAnUnreadableTimeCell() {
    byte[] file =
        new WiseEyeWorkbook(YearMonth.of(2026, 9))
            .employee(1, "00003", "X", new String[] {"8h19"}, new String[] {"17:17"})
            .bytes();

    WiseEyeSheet sheet = parse(file);

    assertThat(sheet.punches())
        .filteredOn(p -> p.error() != null)
        .singleElement()
        .satisfies(p -> assertThat(p.rawTimestamp()).contains("8h19"));
  }

  @Test
  void refusesFilesThatAreNotWiseEyeStatements() {
    byte[] other = new WiseEyeWorkbook(YearMonth.of(2026, 9)).bytes();
    // a sheet without the "Từ ngày … đến ngày …" line
    byte[] broken = java.util.Arrays.copyOf(other, 10);

    assertThatThrownBy(() -> parse(broken)).isInstanceOf(BusinessException.class);
  }
}
