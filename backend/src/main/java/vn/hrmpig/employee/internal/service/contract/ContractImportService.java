package vn.hrmpig.employee.internal.service.contract;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.employee.internal.repository.ContractRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.RowError;
import vn.hrmpig.shared.text.HtmlSanitizer;

/**
 * Opening contracts from Excel (TASK-036 AC6): every row is checked like a contract added by hand
 * (BR-06), against the database and the other rows; one bad row and nothing is written.
 */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class ContractImportService {

  static final String CODE = "Mã nhân viên";
  static final String NUMBER = "Số hợp đồng";
  static final String TYPE = "Loại hợp đồng";
  static final String START = "Ngày bắt đầu";
  static final String END = "Ngày kết thúc";
  static final String NOTE = "Ghi chú";

  private static final int NUMBER_MAX = 50;
  private static final int NOTE_MAX = 5000;

  private static final List<String[]> COLUMNS =
      List.of(
          new String[] {CODE, "Có", "Mã hồ sơ nhân viên của công ty, ví dụ NV00012"},
          new String[] {NUMBER, "Có", "Không trùng trong công ty, tối đa 50 ký tự"},
          new String[] {TYPE, "Có", "Thử việc · Có thời hạn · Không thời hạn"},
          new String[] {START, "Có", "Ngày dd/mm/yyyy"},
          new String[] {
            END, "Theo loại", "Bắt buộc và sau ngày bắt đầu, trừ Không thời hạn (để trống)"
          },
          new String[] {NOTE, "Không", "Tối đa 5000 ký tự"});

  private static final Map<String, ContractType> TYPES =
      Map.of(
          "thu viec", ContractType.PROBATION,
          "probation", ContractType.PROBATION,
          "co thoi han", ContractType.FIXED_TERM,
          "xac dinh thoi han", ContractType.FIXED_TERM,
          "fixed_term", ContractType.FIXED_TERM,
          "khong thoi han", ContractType.INDEFINITE,
          "khong xac dinh thoi han", ContractType.INDEFINITE,
          "indefinite", ContractType.INDEFINITE);

  private final ContractRepository contracts;
  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final AuditFacade audit;

  ContractImportService(
      ContractRepository contracts,
      EmployeeRepository employees,
      EmployeeGuard guard,
      AuditFacade audit) {
    this.contracts = contracts;
    this.employees = employees;
    this.guard = guard;
    this.audit = audit;
  }

  /** The template: the columns and a guide sheet. */
  public static byte[] template() {
    return ExcelSheets.template("Hợp đồng", COLUMNS);
  }

  /**
   * Adds every row of {@code rows} as a contract of {@code companyId}; 422 {@code
   * COMMON_IMPORT_ROWS_INVALID} with every refused row when any is refused.
   *
   * @return how many contracts were added
   */
  @Transactional
  public int importRows(UUID companyId, List<ExcelRow> rows) {
    CallerAccess caller = guard.caller();
    if (!caller.can(companyId, Feature.EMPLOYEES, Action.UPDATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Outside your rights");
    }
    Map<String, Employee> byCode =
        employees.findByCompanyId(companyId).stream()
            .filter(e -> caller.reaches(companyId, e.getUnitId(), e.getAccountId()))
            .collect(Collectors.toMap(e -> key(e.getCode()), Function.identity(), (a, b) -> a));
    List<RowError> errors = new ArrayList<>();
    List<Parsed> parsed = new ArrayList<>();
    for (ExcelRow row : rows) {
      Parsed p = parse(row, byCode, errors);
      if (p != null) {
        parsed.add(p);
      }
    }
    parsed.stream()
        .map(p -> p.employee().getId())
        .distinct()
        .sorted(Comparator.naturalOrder())
        .forEach(employees::findLockedById);
    checkAgainstOthers(companyId, parsed, errors);
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(RowError::row));
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }
    List<EmploymentContract> saved = save(parsed);
    saved.forEach(c -> record(caller, c));
    return saved.size();
  }

  private Parsed parse(ExcelRow row, Map<String, Employee> byCode, List<RowError> errors) {
    final int before = errors.size();
    final Employee employee = employee(row, byCode, errors);
    String number = row.get(NUMBER);
    if (number == null || number.length() > NUMBER_MAX) {
      errors.add(new RowError(row.number(), NUMBER, "Bắt buộc, tối đa 50 ký tự"));
    }
    ContractType type = row.get(TYPE) == null ? null : TYPES.get(fold(row.get(TYPE)));
    if (type == null) {
      errors.add(
          new RowError(row.number(), TYPE, "Chọn Thử việc, Có thời hạn hoặc Không thời hạn"));
    }
    LocalDate start = ExcelImports.date(row.get(START));
    if (start == null) {
      errors.add(new RowError(row.number(), START, "Bắt buộc, dạng dd/mm/yyyy"));
    }
    LocalDate end = end(row, type, start, errors);
    String note = row.get(NOTE);
    if (note != null && note.length() > NOTE_MAX) {
      errors.add(new RowError(row.number(), NOTE, "Tối đa 5000 ký tự"));
    }
    return errors.size() == before
        ? new Parsed(row.number(), employee, number, type, start, end, note)
        : null;
  }

  private static LocalDate end(
      ExcelRow row, ContractType type, LocalDate start, List<RowError> errors) {
    LocalDate end = ExcelImports.date(row.get(END));
    if (row.get(END) != null && end == null) {
      errors.add(new RowError(row.number(), END, "Ngày dạng dd/mm/yyyy"));
    } else if (type != null && start != null && !ContractRules.datesValid(type, start, end)) {
      errors.add(new RowError(row.number(), END, endRule(type)));
    }
    return end;
  }

  private static Employee employee(
      ExcelRow row, Map<String, Employee> byCode, List<RowError> errors) {
    String code = row.get(CODE);
    Employee employee = code == null ? null : byCode.get(key(code));
    if (employee == null) {
      errors.add(
          new RowError(
              row.number(),
              CODE,
              code == null
                  ? "Bắt buộc"
                  : "Không có nhân viên mã " + code + " trong phạm vi của bạn ở công ty này"));
    }
    return employee;
  }

  private static String endRule(ContractType type) {
    return type.hasTerm()
        ? "Hợp đồng có thời hạn cần ngày kết thúc sau ngày bắt đầu"
        : "Hợp đồng không thời hạn để trống ngày kết thúc";
  }

  /** Numbers unique in the company and in the file; no overlap with stored or listed contracts. */
  private void checkAgainstOthers(UUID companyId, List<Parsed> parsed, List<RowError> errors) {
    List<EmploymentContract> stored = contracts.findByCompanyId(companyId);
    Set<String> numbers = new HashSet<>();
    stored.forEach(c -> numbers.add(key(c.getNumber())));
    Map<String, Integer> fileNumbers = new HashMap<>();
    Map<UUID, List<Parsed>> accepted = new HashMap<>();
    for (Parsed p : parsed) {
      String number = key(p.number());
      Integer first = fileNumbers.putIfAbsent(number, p.row());
      if (numbers.contains(number)) {
        errors.add(new RowError(p.row(), NUMBER, "Số hợp đồng đã có trong công ty"));
      } else if (first != null) {
        errors.add(new RowError(p.row(), NUMBER, "Trùng số hợp đồng ở dòng " + first));
      }
      String overlap = overlap(p, stored, accepted.getOrDefault(p.employee().getId(), List.of()));
      if (overlap != null) {
        errors.add(new RowError(p.row(), START, overlap));
      }
      accepted.computeIfAbsent(p.employee().getId(), id -> new ArrayList<>()).add(p);
    }
  }

  private static String overlap(Parsed p, List<EmploymentContract> stored, List<Parsed> earlier) {
    boolean inDb =
        stored.stream()
            .filter(c -> c.getEmployeeId().equals(p.employee().getId()))
            .anyMatch(c ->
                ContractRules.overlaps(
                    c.getStartDate(),
                    ContractRules.lastDay(c.getEndDate(), c.getTerminatedOn()),
                    p.start(),
                    p.end()));
    if (inDb) {
      return "Trùng thời gian với hợp đồng đã có của nhân viên";
    }
    return earlier.stream()
        .filter(o -> ContractRules.overlaps(o.start(), o.end(), p.start(), p.end()))
        .findFirst()
        .map(o -> "Trùng thời gian với hợp đồng ở dòng " + o.row())
        .orElse(null);
  }

  private List<EmploymentContract> save(List<Parsed> parsed) {
    List<EmploymentContract> created = new ArrayList<>();
    for (Parsed p : parsed) {
      Employee e = p.employee();
      EmploymentContract contract =
          new EmploymentContract(e.getGroupId(), e.getCompanyId(), e.getId());
      contract.apply(p.number(), p.type(), p.start(), p.end(), null, HtmlSanitizer.clean(p.note()));
      created.add(contract);
    }
    try {
      return contracts.saveAllAndFlush(created);
    } catch (DataIntegrityViolationException e) {
      throw new BusinessException(
          EmployeeErrorCode.CONTRACT_NUMBER_EXISTS, "Another contract has one of these numbers");
    }
  }

  private void record(CallerAccess caller, EmploymentContract contract) {
    audit.record(
        new AuditEntry(
            contract.getCompanyId(),
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.CREATE,
            ContractService.ENTITY_TYPE,
            contract.getId(),
            List.of("IMPORT")));
  }

  private static String key(String text) {
    return text.strip().toLowerCase(Locale.ROOT);
  }

  /** Lower case without accents: "Không thời hạn" and "khong thoi han" are the same type. */
  private static String fold(String text) {
    String plain =
        Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .replace('đ', 'd')
            .replace('Đ', 'D');
    return plain.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
  }

  private record Parsed(
      int row,
      Employee employee,
      String number,
      ContractType type,
      LocalDate start,
      LocalDate end,
      String note) {}
}
