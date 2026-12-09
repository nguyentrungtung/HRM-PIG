/**
 * Organization: the group, its companies (each one a tenant, ADR-0003) and the unit tree of every
 * company (US-01). Public API: {@link vn.hrmpig.organization.OrganizationFacade} and the SPI {@link
 * vn.hrmpig.organization.UnitMembershipCounter} (.agent/rules/project/modules.md).
 */
@ApplicationModule(allowedDependencies = "shared")
package vn.hrmpig.organization;

import org.springframework.modulith.ApplicationModule;
