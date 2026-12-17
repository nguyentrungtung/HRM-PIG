package vn.hrmpig.payroll.internal.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload.PayslipLineDto;

/**
 * Generates Unicode Vietnamese payslip PDFs on demand using OpenPDF 3.0.5 and embedded Liberation
 * Sans fonts ({@code BaseFont.IDENTITY_H} + {@code Normalizer.Form.NFC}) (UC-21, AC8).
 */
@Component
class PayslipPdfRenderer {

  private static final String REGULAR_FONT = "liberation/LiberationSans-Regular.ttf";
  private static final String BOLD_FONT = "liberation/LiberationSans-Bold.ttf";
  private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final Color HEADER_BG = new Color(241, 245, 249);
  private static final Color ACCENT_BG = new Color(239, 246, 255);
  private static final Color BORDER = new Color(203, 213, 225);

  private final byte[] regularBytes;
  private final byte[] boldBytes;

  PayslipPdfRenderer() {
    this.regularBytes = loadResource(REGULAR_FONT);
    this.boldBytes = loadResource(BOLD_FONT);
  }

  /** Renders a complete Vietnamese payslip PDF for {@code slip}. */
  byte[] render(String companyName, PayslipDetailResponse slip) {
    try {
      BaseFont regular =
          BaseFont.createFont(
              "LiberationSans-Regular.ttf",
              BaseFont.IDENTITY_H,
              BaseFont.EMBEDDED,
              true,
              regularBytes,
              null);
      BaseFont bold =
          BaseFont.createFont(
              "LiberationSans-Bold.ttf",
              BaseFont.IDENTITY_H,
              BaseFont.EMBEDDED,
              true,
              boldBytes,
              null);
      final Font titleFont = new Font(bold, 15, Font.NORMAL, new Color(15, 23, 42));
      final Font subFont = new Font(regular, 10, Font.NORMAL, new Color(71, 85, 105));
      final PdfFonts fonts =
          new PdfFonts(
              new Font(regular, 9.5f, Font.NORMAL, new Color(15, 23, 42)),
              new Font(bold, 9.5f, Font.NORMAL, new Color(15, 23, 42)));

      ByteArrayOutputStream out = new ByteArrayOutputStream();
      Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
      PdfWriter.getInstance(doc, out);
      doc.open();

      Paragraph title =
          new Paragraph(
              nfc("PHIẾU LƯƠNG THÁNG " + YearMonth.parse(slip.month()).format(MONTH_FMT)),
              titleFont);
      title.setAlignment(Element.ALIGN_CENTER);
      doc.add(title);

      if (companyName != null && !companyName.isBlank()) {
        Paragraph company = new Paragraph(nfc(companyName), subFont);
        company.setAlignment(Element.ALIGN_CENTER);
        company.setSpacingAfter(12);
        doc.add(company);
      }

      doc.add(infoTable(slip, fonts));
      doc.add(itemsTable(slip.items(), fonts));
      doc.add(summaryTable(slip, fonts));

      Paragraph footer =
          new Paragraph(
              nfc(
                  "Phiếu lương điện tử phát hành từ hệ thống HRM. Vui lòng bảo mật thu nhập cá"
                      + " nhân."),
              new Font(regular, 8.5f, Font.NORMAL, new Color(100, 116, 139)));
      footer.setSpacingBefore(14);
      doc.add(footer);

      doc.close();
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static PdfPTable infoTable(PayslipDetailResponse s, PdfFonts fonts) {
    PdfPTable t = new PdfPTable(new float[] {22f, 28f, 22f, 28f});
    t.setWidthPercentage(100);
    t.setSpacingAfter(10);
    addField(t, "Mã nhân viên", s.employeeCode(), fonts);
    addField(t, "Họ và tên", s.employeeName(), fonts);
    addField(t, "Đơn vị", nonEmpty(s.unitName()), fonts);
    addField(t, "Kỳ lương", s.month(), fonts);
    addField(
        t,
        "Công chuẩn / hưởng lương",
        fmtDec(s.standardUnits()) + " / " + fmtDec(s.paidUnits()),
        fonts);
    addField(t, "Ngân hàng", bankLabel(s.bankName(), s.bankBranch()), fonts);
    return t;
  }

  private static PdfPTable itemsTable(List<PayslipLineDto> items, PdfFonts fonts) {
    PdfPTable t = new PdfPTable(new float[] {48f, 24f, 28f});
    t.setWidthPercentage(100);
    t.setSpacingAfter(10);
    t.addCell(headerCell("Khoản lương", fonts.bold(), Element.ALIGN_LEFT));
    t.addCell(headerCell("Nhóm", fonts.bold(), Element.ALIGN_LEFT));
    t.addCell(headerCell("Số tiền (VND)", fonts.bold(), Element.ALIGN_RIGHT));
    items.stream()
        .sorted(Comparator.comparingInt(PayslipLineDto::displayOrder))
        .forEach(line -> {
          t.addCell(cell(line.name(), fonts.body(), Element.ALIGN_LEFT, null));
          t.addCell(cell(kindLabel(line.kind()), fonts.body(), Element.ALIGN_LEFT, null));
          t.addCell(cell(fmtVnd(line.amount()), fonts.body(), Element.ALIGN_RIGHT, null));
        });
    return t;
  }

  private static PdfPTable summaryTable(PayslipDetailResponse s, PdfFonts fonts) {
    PdfPTable t = new PdfPTable(new float[] {65f, 35f});
    t.setWidthPercentage(100);
    addSummaryRow(t, "Tổng thu nhập", s.grossAmount(), fonts.body(), null);
    addSummaryRow(t, "Thưởng", s.bonusAmount(), fonts.body(), null);
    addSummaryRow(t, "Bảo hiểm bắt buộc (NLĐ)", s.insuranceAmount(), fonts.body(), null);
    addSummaryRow(t, "Thu nhập tính thuế", s.taxableIncomeAmount(), fonts.body(), null);
    addSummaryRow(t, "Thuế TNCN", s.pitAmount(), fonts.body(), null);
    addSummaryRow(t, "Khấu trừ khác", s.otherDeductionAmount(), fonts.body(), null);
    addSummaryRow(t, "THỰC LĨNH", s.netAmount(), fonts.bold(), ACCENT_BG);
    return t;
  }

  private static void addField(PdfPTable t, String label, String value, PdfFonts fonts) {
    t.addCell(cell(label, fonts.bold(), Element.ALIGN_LEFT, HEADER_BG));
    t.addCell(cell(value, fonts.body(), Element.ALIGN_LEFT, null));
  }

  private record PdfFonts(Font body, Font bold) {}

  private static void addSummaryRow(PdfPTable t, String label, long amount, Font font, Color bg) {
    t.addCell(cell(label, font, Element.ALIGN_LEFT, bg));
    t.addCell(cell(fmtVnd(amount) + " đ", font, Element.ALIGN_RIGHT, bg));
  }

  private static PdfPCell headerCell(String text, Font bold, int align) {
    return cell(text, bold, align, HEADER_BG);
  }

  private static PdfPCell cell(String text, Font font, int align, Color bg) {
    PdfPCell c = new PdfPCell(new Phrase(nfc(text == null ? "" : text), font));
    c.setHorizontalAlignment(align);
    c.setPadding(6);
    c.setBorder(Rectangle.BOX);
    c.setBorderColor(BORDER);
    if (bg != null) {
      c.setBackgroundColor(bg);
    }
    return c;
  }

  private static String kindLabel(FormulaItemKind kind) {
    if (kind == null) {
      return "";
    }
    return switch (kind) {
      case TAXABLE_INCOME -> "Thu nhập chịu thuế";
      case NON_TAXABLE_INCOME -> "Không chịu thuế / Giảm trừ";
      case DEDUCTION -> "Khấu trừ";
    };
  }

  private static String bankLabel(String name, String branch) {
    if (name == null || name.isBlank()) {
      return "—";
    }
    return branch == null || branch.isBlank() ? name : name + " — " + branch;
  }

  private static String nonEmpty(String value) {
    return value == null || value.isBlank() ? "—" : value;
  }

  private static String fmtDec(BigDecimal value) {
    return value == null ? "0" : value.stripTrailingZeros().toPlainString();
  }

  private static String fmtVnd(long amount) {
    DecimalFormatSymbols sym = new DecimalFormatSymbols(Locale.of("vi", "VN"));
    sym.setGroupingSeparator('.');
    DecimalFormat df = new DecimalFormat("#,##0", sym);
    return df.format(amount);
  }

  private static String nfc(String raw) {
    return Normalizer.normalize(raw, Normalizer.Form.NFC);
  }

  private static byte[] loadResource(String path) {
    try (InputStream in = PayslipPdfRenderer.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalStateException("Missing embedded PDF font resource: " + path);
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
