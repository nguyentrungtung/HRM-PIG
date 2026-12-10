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

  private final Map<String, UUID> companies = new LinkedHashMap<>();
  private final Map<String, Map<String, UUID>> units = new LinkedHashMap<>();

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

  private Map<String, UUID> unitsOf(String companyCode) {
    company(companyCode);
    return units.get(companyCode);
  }
}
