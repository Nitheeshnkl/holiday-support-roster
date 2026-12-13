package com.holidayroster.organization.web;

import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.domain.Team;
import com.holidayroster.organization.domain.TeamMembership;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import jakarta.validation.constraints.Max;

/**
 * Legacy {@code /api/v1} organization endpoints retained for backwards compatibility.
 *
 * @deprecated Prefer {@link OrganizationV2Controller} ({@code /api/v2}) for new integrations;
 *     note that {@code /api/v1/employees} preserves its {@code displayName} contract.
 */
@Deprecated(since = "v2", forRemoval = false)
@RestController
@RequestMapping("/api/v1")
public class OrganizationController {
    private final OrganizationService service;
    public OrganizationController(OrganizationService service) { this.service = service; }

    @GetMapping("/employees")
    @PreAuthorize("@organizationAuthorization.hasPermission(authentication, 'ORG.USER.READ')")
    public V1EmployeePage listEmployees(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            @RequestParam(required = false) Boolean active,
            Authentication authentication) {
        Page<com.holidayroster.organization.domain.Employee> result =
                service.listEmployees(page, pageSize, active, authentication);
        return new V1EmployeePage(result.getContent().stream().map(V1EmployeeView::from).toList(),
                meta(result));
    }

    @PostMapping("/employees")
    @ResponseStatus(HttpStatus.CREATED)
    public V1EmployeeView createEmployee(@Valid @RequestBody V1EmployeeInput input,
            Authentication authentication) {
        return V1EmployeeView.from(service.createLegacyEmployee(input.employeeCode(),
                input.displayName(), input.workEmail(), input.employmentStartDate(),
                input.employmentEndDate(), input.rotationEligible(), authentication));
    }

    @GetMapping("/employees/{employeeId}")
    @PreAuthorize("@organizationAuthorization.hasPermission(authentication, 'ORG.USER.READ')")
    public V1EmployeeView getEmployee(@PathVariable Long employeeId,
            Authentication authentication) {
        return V1EmployeeView.from(service.getEmployee(employeeId, authentication));
    }

    @PatchMapping("/employees/{employeeId}")
    public ResponseEntity<V1EmployeeView> updateEmployee(@PathVariable Long employeeId,
            @RequestHeader("If-Match") String ifMatch,
            @Valid @RequestBody V1EmployeeInput input,
            Authentication authentication) {
        var employee = service.updateLegacyEmployee(employeeId, ifMatch, input.employeeCode(),
                input.displayName(), input.workEmail(), input.employmentStartDate(),
                input.employmentEndDate(), input.rotationEligible(), authentication);
        return ResponseEntity.ok().eTag(OrganizationService.etag(employee.getRowVersion()))
                .body(V1EmployeeView.from(employee));
    }

    @GetMapping("/authorization/roles")
    public RoleList listRoles(@RequestParam(defaultValue="0") @Min(0) int page,
                              @RequestParam(defaultValue="25") @Min(1) @Max(100) int pageSize,
                              Authentication authentication) {
        Page<OrganizationService.RoleView> result = service.listRoles(page, pageSize, authentication);
        return new RoleList(result.getContent(), meta(result));
    }

    @GetMapping("/employees/{employeeId}/role-assignments")
    public RoleAssignmentList listRoleAssignments(@PathVariable Long employeeId,
            @RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        Page<OrganizationService.RoleAssignmentView> result =
                service.listRoleAssignments(employeeId, page, pageSize, authentication);
        return new RoleAssignmentList(result.getContent(), meta(result));
    }

    @PostMapping("/employees/{employeeId}/role-assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationService.RoleAssignmentView createRoleAssignment(
            @PathVariable Long employeeId, @Valid @RequestBody RoleAssignmentInput input,
            Authentication authentication) {
        return service.createRoleAssignment(employeeId, input.roleId(), input.effectiveFrom(),
                input.effectiveTo(), authentication);
    }

    @GetMapping("/teams")
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.USER.READ', false)")
    public TeamPage listTeams(@RequestParam(defaultValue = "0") @Min(0) int page,
                              @RequestParam(defaultValue = "25") @Min(1) int pageSize,
                              Authentication authentication) {
        Page<Team> result = service.listTeams(page, pageSize, authentication);
        return new TeamPage(result.getContent().stream().map(TeamView::from).toList(), meta(result));
    }

    @PostMapping("/teams")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.TEAM.MANAGE', true)")
    public TeamView createTeam(@Valid @RequestBody TeamInput input, Authentication authentication) {
        return TeamView.from(service.createTeam(input.code(), input.name(), authentication));
    }

    @GetMapping("/employees/{employeeId}/team-memberships")
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.USER.READ', false)")
    public MembershipList listMemberships(@PathVariable Long employeeId, Authentication authentication) {
        List<TeamMembershipView> items = service.memberships(employeeId, authentication).stream().map(TeamMembershipView::from).toList();
        return new MembershipList(items);
    }

    @PostMapping("/employees/{employeeId}/team-memberships")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@organizationAuthorization.hasOrganizationPermission(authentication, 'ORG.MEMBERSHIP.MANAGE', true)")
    public TeamMembershipView addMembership(@PathVariable Long employeeId, @Valid @RequestBody MembershipInput input,
                                            Authentication authentication) {
        return TeamMembershipView.from(service.addMembership(employeeId, input.teamId(), input.effectiveFrom(), input.effectiveTo(), authentication));
    }

    private static PageMeta meta(Page<?> page) { return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages()); }
    /** API v1 compatibility contract; API v2 request DTOs enforce the approved 120 limit. */
    public record TeamInput(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 160) String name) {}
    public record TeamView(Long id, String code, String name, boolean active) {
        static TeamView from(Team t) { return new TeamView(t.getId(), t.getCode(), t.getName(), t.getStatus() == Team.Status.ACTIVE); }
    }
    public record TeamPage(List<TeamView> items, PageMeta page) {}
    public record PageMeta(int number, int size, long totalElements, int totalPages) {}
    public record MembershipInput(@NotNull Long teamId, @NotNull LocalDate effectiveFrom, LocalDate effectiveTo) {}
    public record TeamMembershipView(Long id, Long employeeId, Long teamId, LocalDate effectiveFrom, LocalDate effectiveTo, String status) {
        static TeamMembershipView from(TeamMembership m) {
            return new TeamMembershipView(m.getId(), m.getEmployeeId(), m.getTeamId(), m.getValidFrom(), m.getValidTo(), m.getStatus().name());
        }
    }
    public record MembershipList(List<TeamMembershipView> items) {}
    public record V1EmployeeInput(@NotBlank @Size(max = 40) String employeeCode,
            @NotBlank @Size(max = 160) String displayName,
            @NotBlank @jakarta.validation.constraints.Email @Size(max = 254) String workEmail,
            LocalDate employmentStartDate, LocalDate employmentEndDate,
            boolean rotationEligible) {}
    public record V1EmployeeView(Long id, String employeeCode, String displayName,
            String workEmail, LocalDate employmentStartDate, LocalDate employmentEndDate,
            boolean rotationEligible, boolean active, long rowVersion) {
        static V1EmployeeView from(com.holidayroster.organization.domain.Employee employee) {
            return new V1EmployeeView(employee.getId(), employee.getEmployeeCode(),
                    employee.getDisplayName(), employee.getWorkEmail(),
                    employee.getEmploymentStartDate(), employee.getEmploymentEndDate(),
                    employee.getRotationEligibleFrom() != null,
                    employee.getStatus() == com.holidayroster.organization.domain.Employee.Status.ACTIVE,
                    employee.getRowVersion());
        }
    }
    public record V1EmployeePage(List<V1EmployeeView> items, PageMeta page) {}
    public record RoleList(List<OrganizationService.RoleView> items, PageMeta page) {}
    public record RoleAssignmentInput(@NotNull Long roleId, @NotNull LocalDate effectiveFrom,
                                      LocalDate effectiveTo) {}
    public record RoleAssignmentList(List<OrganizationService.RoleAssignmentView> items,
                                     PageMeta page) {}
}
