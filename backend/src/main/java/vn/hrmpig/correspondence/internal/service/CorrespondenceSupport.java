package vn.hrmpig.correspondence.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceRegister;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceRegisterRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Shared query, locking, and lookup helpers for correspondence services. */
final class CorrespondenceSupport {

  record BaseFilter(
      UUID companyId,
      LetterDirection direction,
      UUID registerId,
      Integer year,
      LetterStatus status) {}

  private CorrespondenceSupport() {}

  static Map<UUID, String> registerNames(
      CorrespondenceRegisterRepository registers, List<CorrespondenceLetter> content) {
    List<UUID> registerIds =
        content.stream().map(CorrespondenceLetter::getRegisterId).distinct().toList();
    if (registerIds.isEmpty()) {
      return Map.of();
    }
    return registers.findByIdIn(registerIds).stream()
        .collect(Collectors.toMap(CorrespondenceRegister::getId, CorrespondenceRegister::getName));
  }

  static List<Predicate> basePredicates(
      Root<CorrespondenceLetter> root, CriteriaBuilder cb, BaseFilter filter) {
    List<Predicate> predicates = new ArrayList<>();
    predicates.add(cb.equal(root.get("companyId"), filter.companyId()));
    predicates.add(cb.equal(root.get("direction"), filter.direction()));
    if (filter.registerId() != null) {
      predicates.add(cb.equal(root.get("registerId"), filter.registerId()));
    }
    if (filter.year() != null) {
      predicates.add(cb.equal(root.get("year"), filter.year()));
    }
    if (filter.status() != null) {
      predicates.add(cb.equal(root.get("status"), filter.status()));
    }
    return predicates;
  }

  static void addSearchPredicate(
      List<Predicate> predicates,
      Root<CorrespondenceLetter> root,
      CriteriaBuilder cb,
      String rawQuery,
      String... fields) {
    String q = CorrespondenceRules.trimToNull(rawQuery);
    if (q == null) {
      return;
    }
    String pattern = "%" + q.toLowerCase(Locale.ROOT) + "%";
    Predicate[] likes = new Predicate[fields.length];
    for (int i = 0; i < fields.length; i++) {
      likes[i] = cb.like(cb.lower(root.get(fields[i])), pattern);
    }
    predicates.add(cb.or(likes));
  }

  static CorrespondenceLetter lockLetter(
      CorrespondenceLetterRepository letters, UUID id, LetterDirection direction) {
    return letters
        .findForUpdateById(id)
        .filter(l -> l.getDirection() == direction)
        .orElseThrow(() ->
            new BusinessException(
                CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
  }

  static String actorName(EmployeeFacade employees, CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  static void checkCompany(OrganizationFacade orgs, UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }
}
