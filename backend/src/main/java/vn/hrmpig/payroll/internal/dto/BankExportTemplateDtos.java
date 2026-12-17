package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import vn.hrmpig.payroll.internal.entity.BankExportField;

/** Request and response DTOs for flexible bank payout Excel export templates (US-35, Q1). */
public final class BankExportTemplateDtos {

  /** Default transfer note pattern for bank payout sheets. */
  public static final String DEFAULT_NOTE_PATTERN =
      "Luong thang {month} - {employee_code} - {full_name}";

  /** Built-in 7-column standard bank transfer layout (Q1). */
  public static final List<BankExportColumnDto> STANDARD_COLUMNS =
      List.of(
          new BankExportColumnDto("EMPLOYEE_CODE", "Mã NV"),
          new BankExportColumnDto("FULL_NAME", "Họ tên"),
          new BankExportColumnDto("BANK_ACCOUNT", "Số TK"),
          new BankExportColumnDto("BANK_NAME", "Ngân hàng"),
          new BankExportColumnDto("BANK_BRANCH", "Chi nhánh"),
          new BankExportColumnDto("NET_AMOUNT", "Thực lĩnh"),
          new BankExportColumnDto("TRANSFER_NOTE", "Nội dung CK"));

  /** Built-in 5-column Vietcombank layout seeded for demo companies. */
  public static final List<BankExportColumnDto> VCB_COLUMNS =
      List.of(
          new BankExportColumnDto("STT", "STT"),
          new BankExportColumnDto("FULL_NAME", "Tên người hưởng"),
          new BankExportColumnDto("BANK_ACCOUNT", "Số tài khoản"),
          new BankExportColumnDto("NET_AMOUNT", "Số tiền"),
          new BankExportColumnDto("TRANSFER_NOTE", "Nội dung chuyển khoản"));

  private BankExportTemplateDtos() {}

  /** One configured column mapping an allowlisted {@code BankExportField} to a header label. */
  public record BankExportColumnDto(
      @NotBlank String fieldKey, @NotBlank @Size(max = 80) String header) {
    /**
     * Parses {@code fieldKey} against {@link BankExportField} or throws IllegalArgumentException.
     */
    public BankExportField resolvedField() {
      return BankExportField.valueOf(fieldKey.strip().toUpperCase(Locale.ROOT));
    }
  }

  /** Create or update payload for a company bank payout Excel template. */
  public record SaveBankTemplateRequest(
      @NotBlank @Size(max = 120) String name,
      @Size(max = 40) String bankCode,
      boolean isDefault,
      @Size(max = 200) String transferNotePattern,
      @NotNull @Valid List<BankExportColumnDto> columns,
      Long version) {}

  /** Persisted bank export template configuration. */
  public record BankExportTemplateResponse(
      UUID id,
      UUID companyId,
      String name,
      String bankCode,
      boolean isDefault,
      String transferNotePattern,
      List<BankExportColumnDto> columns,
      long version) {}
}
