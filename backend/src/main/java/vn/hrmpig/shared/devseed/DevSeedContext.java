package vn.hrmpig.shared.devseed;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * What the demo seed steps hand to each other within one run (TASK-050): companies and units by
 * code, in the order they were created, and the e-mail convention of the demo accounts. Holds no
 * business data of its own.
 */
public final class DevSeedContext {

  /**
   * E-mail prefixes of the demo accounts of every company, one per template role in this order:
   * Quản trị, HR, Quản lý, Nhân viên.
   */
  public static final List<String> ACCOUNT_PREFIXES = List.of("admin", "hr", "quanly", "nhanvien");

  /** E-mail prefix of the demo manager, who leads {@link #managedUnit(String)}. */
  public static final String MANAGER_PREFIX = "quanly";

  /** E-mail prefix of the demo staff member, who reports to the demo manager. */
  public static final String STAFF_PREFIX = "nhanvien";

  private final Map<String, UUID> companies = new LinkedHashMap<>();
  private final Map<String, Map<String, UUID>> units = new LinkedHashMap<>();
  private final Map<String, String> managedUnits = new LinkedHashMap<>();
  private final Map<String, Map<String, UUID>> accountHolders = new LinkedHashMap<>();

  /**
   * E-mail of a demo account, e.g. {@code quanly.pig@hrm.local}.
   *
   * @param prefix one of {@link #ACCOUNT_PREFIXES}
   * @param companyCode code of the company
   * @return the e-mail
   */
  public static String accountEmail(String prefix, String companyCode) {
    return prefix + "." + companyCode.toLowerCase(Locale.ROOT) + "@hrm.local";
  }

  /**
   * Records a created company.
   *
   * @param code company code
   * @param id company id
   */
  public void putCompany(String code, UUID id) {
    companies.put(code, id);
    units.put(code, new LinkedHashMap<>());
  }

  /**
   * Records a created unit of a recorded company.
   *
   * @param companyCode company code
   * @param unitCode unit code
   * @param id unit id
   */
  public void putUnit(String companyCode, String unitCode, UUID id) {
    unitsOf(companyCode).put(unitCode, id);
  }

  /**
   * Codes of the created companies, in creation order.
   *
   * @return the codes
   */
  public List<String> companyCodes() {
    return List.copyOf(companies.keySet());
  }

  /**
   * Id of a created company.
   *
   * @param code company code
   * @return the id
   */
  public UUID company(String code) {
    UUID id = companies.get(code);
    if (id == null) {
      throw new IllegalStateException("No demo company " + code);
    }
    return id;
  }

  /**
   * Codes of the company's created units, in creation order (parents first).
   *
   * @param companyCode company code
   * @return the codes
   */
  public List<String> unitCodes(String companyCode) {
    return new ArrayList<>(unitsOf(companyCode).keySet());
  }

  /**
   * Id of a created unit.
   *
   * @param companyCode company code
   * @param unitCode unit code
   * @return the id
   */
  public UUID unit(String companyCode, String unitCode) {
    UUID id = unitsOf(companyCode).get(unitCode);
    if (id == null) {
      throw new IllegalStateException("No demo unit " + companyCode + "/" + unitCode);
    }
    return id;
  }

  /**
   * Marks the recorded unit the company's demo manager leads (and works in).
   *
   * @param companyCode company code
   * @param unitCode code of a recorded unit
   */
  public void putManagedUnit(String companyCode, String unitCode) {
    unit(companyCode, unitCode);
    managedUnits.put(companyCode, unitCode);
  }

  /**
   * Id of the unit the company's demo manager leads.
   *
   * @param companyCode company code
   * @return the unit id
   */
  public UUID managedUnit(String companyCode) {
    String unitCode = managedUnits.get(companyCode);
    if (unitCode == null) {
      throw new IllegalStateException("No managed demo unit in " + companyCode);
    }
    return unit(companyCode, unitCode);
  }

  /**
   * Records the employee record of a demo account (TASK-026: unit heads, direct managers).
   *
   * @param companyCode company code
   * @param prefix one of {@link #ACCOUNT_PREFIXES}
   * @param employeeId the employee record
   */
  public void putAccountHolder(String companyCode, String prefix, UUID employeeId) {
    company(companyCode);
    accountHolders.computeIfAbsent(companyCode, c -> new LinkedHashMap<>()).put(prefix, employeeId);
  }

  /**
   * Employee record of a demo account.
   *
   * @param companyCode company code
   * @param prefix one of {@link #ACCOUNT_PREFIXES}
   * @return the employee id
   */
  public UUID accountHolder(String companyCode, String prefix) {
    UUID id = accountHolders.getOrDefault(companyCode, Map.of()).get(prefix);
    if (id == null) {
      throw new IllegalStateException("No demo " + prefix + " employee in " + companyCode);
    }
    return id;
  }

  private Map<String, UUID> unitsOf(String companyCode) {
    company(companyCode);
    return units.get(companyCode);
  }
}
