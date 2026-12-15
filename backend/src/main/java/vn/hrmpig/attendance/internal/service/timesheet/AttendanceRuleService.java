package vn.hrmpig.attendance.internal.service.timesheet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleResponse;
import vn.hrmpig.attendance.internal.dto.AttendanceSymbolDto;
import vn.hrmpig.attendance.internal.entity.AttendanceRule;
import vn.hrmpig.attendance.internal.repository.AttendanceRuleRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/** Reads and saves the timesheet rule of a company (TASK-036 §3 B). */
@Service
public class AttendanceRuleService {

  private static final TypeReference<Map<String, String>> SYMBOLS = new TypeReference<>() {};

  private final AttendanceRuleRepository rules;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;
  private final JsonMapper json = JsonMapper.builder().build();

  /** Wires the repository, organization facade and guard. */
  public AttendanceRuleService(
      AttendanceRuleRepository rules, OrganizationFacade organization, AttendanceGuard guard) {
    this.rules = rules;
    this.organization = organization;
    this.guard = guard;
  }

  /** The rule in force for HR to read; the defaults when the company never saved one. */
  @Transactional(readOnly = true)
  public AttendanceRuleResponse get(UUID companyId) {
    guard.checkView(companyId);
    Optional<AttendanceRule> saved = rules.findByCompanyId(companyId);
    return toResponse(companyId, saved.map(this::toRule).orElse(TimesheetRule.defaults()), saved);
  }

  /** Saves the rule; refuses a form opened before someone else saved (409). */
  @Transactional
  public AttendanceRuleResponse update(UUID companyId, AttendanceRuleRequest request) {
    guard.checkManage(companyId);
    check(request);
    Optional<AttendanceRule> existing = rules.findByCompanyId(companyId);
    existing.ifPresent(rule -> StaleEdits.check(request.version(), rule.getVersion()));
    AttendanceRule rule =
        existing.orElseGet(() -> new AttendanceRule(organization.groupId(), companyId));
    rule.apply(
        new AttendanceRule.Thresholds(
            request.lateBuckets(),
            request.lateStayFromMinutes(),
            request.loseSessionAfterMinutes(),
            request.explainWindowDays()),
        new int[] {
          request.overtimeRateWeekday(),
          request.overtimeRateWeeklyOff(),
          request.overtimeRateHoliday()
        },
        request.standardDaysFixed(),
        json.writeValueAsString(request.symbols()));
    AttendanceRule saved = rules.saveAndFlush(rule);
    return toResponse(companyId, toRule(saved), Optional.of(saved));
  }

  /**
   * The rule in {@code request}, checked like a save but not stored: for "Tính thử" (AC21). Needs
   * ATTENDANCE:UPDATE, as saving it would.
   */
  public TimesheetRule unsaved(UUID companyId, AttendanceRuleRequest request) {
    guard.checkManage(companyId);
    check(request);
    return new TimesheetRule(
        request.lateBuckets(),
        request.lateStayFromMinutes(),
        request.loseSessionAfterMinutes(),
        request.explainWindowDays(),
        new TimesheetRule.OvertimeRates(
            request.overtimeRateWeekday(),
            request.overtimeRateWeeklyOff(),
            request.overtimeRateHoliday()),
        new TimesheetRule.StandardDays(request.standardDaysFixed()),
        request.symbols());
  }

  /** Every code of {@code rule} with the symbol shown for it, in legend order. */
  public static List<AttendanceSymbolDto> legendOf(TimesheetRule rule) {
    List<AttendanceSymbolDto> legend = new ArrayList<>();
    rule.legend()
        .forEach((code, symbol) ->
            legend.add(
                new AttendanceSymbolDto(code, symbol, TimesheetRule.DEFAULT_SYMBOLS.get(code))));
    return legend;
  }

  /** The rule the timesheet of {@code companyId} is computed with (no permission check). */
  @Transactional(readOnly = true)
  public TimesheetRule ruleOf(UUID companyId) {
    return rules.findByCompanyId(companyId).map(this::toRule).orElse(TimesheetRule.defaults());
  }

  private TimesheetRule toRule(AttendanceRule rule) {
    return new TimesheetRule(
        rule.getLateBuckets(),
        rule.getLateStayFromMinutes(),
        rule.getLoseSessionAfterMinutes(),
        rule.getExplainWindowDays(),
        new TimesheetRule.OvertimeRates(
            rule.getOtRateWeekday(), rule.getOtRateWeeklyOff(), rule.getOtRateHoliday()),
        new TimesheetRule.StandardDays(rule.getStandardDaysFixed()),
        json.readValue(rule.getSymbolsJson(), SYMBOLS));
  }

  /** Buckets strictly ascending, known codes only, and no symbol shown for two codes. */
  private static void check(AttendanceRuleRequest request) {
    List<Integer> buckets = request.lateBuckets();
    for (int i = 1; i < buckets.size(); i++) {
      require(buckets.get(i) > buckets.get(i - 1), "late buckets must be strictly ascending");
    }
    Set<String> unknown = new HashSet<>(request.symbols().keySet());
    unknown.removeAll(TimesheetRule.DEFAULT_SYMBOLS.keySet());
    require(unknown.isEmpty(), "unknown symbol codes " + unknown);
    TimesheetRule rule = TimesheetRule.defaults().withSymbols(request.symbols());
    Set<String> shown = new HashSet<>();
    for (String symbol : rule.legend().values()) {
      require(shown.add(symbol.strip()), "symbol '" + symbol + "' is used twice");
    }
  }

  private static void require(boolean condition, String detail) {
    if (!condition) {
      throw new BusinessException(AttendanceErrorCode.RULE_INVALID, detail);
    }
  }

  private static AttendanceRuleResponse toResponse(
      UUID companyId, TimesheetRule rule, Optional<AttendanceRule> saved) {
    List<AttendanceSymbolDto> legend = legendOf(rule);
    return new AttendanceRuleResponse(
        companyId,
        rule.lateBuckets(),
        rule.lateStayFromMinutes(),
        rule.loseSessionAfterMinutes(),
        rule.explainWindowDays(),
        rule.overtime().weekday(),
        rule.overtime().weeklyOff(),
        rule.overtime().holiday(),
        rule.standardDays().fixed(),
        legend,
        saved.map(AttendanceRule::getVersion).orElse(null));
  }
}
