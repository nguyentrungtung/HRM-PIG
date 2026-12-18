package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload.PayslipLineDto;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;

/** Verifies Unicode Vietnamese rendering (NFC/NFD) in {@link PayslipPdfRenderer} (AC8, R4). */
class PayslipPdfRendererTest {

  @Test
  void rendersVietnameseDiacriticsCleanlyForBothNfcAndNfdInput() throws Exception {
    PayslipPdfRenderer renderer = new PayslipPdfRenderer();
    String nfdName = Normalizer.normalize("Nguyễn Văn Đạt", Normalizer.Form.NFD);
    PayslipDetailResponse detail =
        new PayslipDetailResponse(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "2027-03",
            PayrollRunStatus.CLOSED,
            UUID.randomUUID(),
            "NV001",
            nfdName,
            "Phòng Kế toán — Tài chính",
            false,
            new BigDecimal("22"),
            new BigDecimal("22"),
            new BigDecimal("22"),
            1_000_000L,
            200_000L,
            21_730_000L,
            1_890_000L,
            8_110_000L,
            561_000L,
            19_079_000L,
            "Vietcombank",
            "Chi nhánh Sở giao dịch",
            null,
            Map.of(),
            List.of(
                new PayslipLineDto(
                    "luong_theo_cong",
                    "Lương theo công",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    20_000_000L),
                new PayslipLineDto(
                    "thue_tncn", "Thuế TNCN", FormulaItemKind.DEDUCTION, 2, 561_000L),
                new PayslipLineDto(
                    "thuc_linh", "Thực lĩnh", FormulaItemKind.TAXABLE_INCOME, 3, 19_079_000L)),
            0L);

    byte[] pdf = renderer.render("Công ty Cổ phần Chăn nuôi Việt Nam", detail);
    assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    try (PdfReader reader = new PdfReader(pdf)) {
      String text = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(text)
          .contains("PHIẾU LƯƠNG THÁNG 03/2027")
          .contains("Nguyễn Văn Đạt")
          .contains("Lương theo công")
          .contains("Thuế TNCN")
          .contains("Thực lĩnh")
          .contains("19.079.000");
    }
  }
}
