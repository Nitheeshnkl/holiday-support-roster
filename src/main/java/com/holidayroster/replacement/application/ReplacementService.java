package com.holidayroster.replacement.application;

import com.holidayroster.calendar.application.RecurringHolidayPolicy;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.authorization.domain.ApprovalAuthorityGrant;
import com.holidayroster.authorization.infrastructure.ApprovalAuthorityGrantRepository;
import com.holidayroster.availability.domain.AvailabilityRecord;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.replacement.domain.AssignmentChange;
import com.holidayroster.replacement.domain.ReplacementDecision;
import com.holidayroster.replacement.domain.ReplacementRequest;
import com.holidayroster.replacement.domain.StandbyVacancy;
import com.holidayroster.replacement.infrastructure.AssignmentChangeRepository;
import com.holidayroster.replacement.infrastructure.ReplacementDecisionRepository;
import com.holidayroster.replacement.infrastructure.ReplacementRequestRepository;
import com.holidayroster.replacement.infrastructure.StandbyVacancyRepository;
import com.holidayroster.roster.domain.Assignment;
import com.holidayroster.roster.domain.RosterPeriod;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.RosterPeriodRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages employee replacement requests and manager approval/rejection decisions.
 *
 * <p>Key business rules:
 * <ul>
 *   <li>Employees may submit requests only for their own today/future {@code PUBLISHED} {@code PRIMARY} assignments.</li>
 *   <li>Approvals enforce scoped {@code REPLACEMENT.APPROVE} authority and recusal (managers cannot approve their own request).</li>
 *   <li>When approved, the designated eligible and available {@code STANDBY} employee is immediately promoted to {@code PRIMARY}
 *       on a newly published {@link RosterVersion}, with atomic outbox notifications and standby vacancy backfill/tracking.</li>
 * </ul>
 */
@Service
public class ReplacementService {
    private static final String APPROVAL = "REPLACEMENT.APPROVE";
    private static final List<String> OPEN_STATUSES =
            List.of("SUBMITTED", "AWAITING_MANAGER_DECISION", "UNRESOLVED_STAFFING_GAP");

    private final ReplacementRequestRepository requests;
    private final StandbyVacancyRepository standbyVacancies;
    private final ReplacementDecisionRepository decisions;
    private final AssignmentChangeRepository changes;
    private final ApprovalAuthorityGrantRepository grants;
    private final AssignmentRepository assignments;
    private final RosterSlotRepository slots;
    private final RosterVersionRepository versions;
    private final RosterPeriodRepository periods;
    private final HolidayRepository holidays;
    private final EmployeeRepository employees;
    private final TeamMembershipRepository memberships;
    private final AvailabilityRepository availability;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final NotificationOutboxRepository notifications;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final OrganizationBusinessDatePolicy businessDates;

    public ReplacementService(ReplacementRequestRepository requests,
                              StandbyVacancyRepository standbyVacancies,
                              ReplacementDecisionRepository decisions,
                              AssignmentChangeRepository changes, ApprovalAuthorityGrantRepository grants,
                              AssignmentRepository assignments, RosterSlotRepository slots,
                              RosterVersionRepository versions, RosterPeriodRepository periods,
                              HolidayRepository holidays, EmployeeRepository employees,
                              TeamMembershipRepository memberships, AvailabilityRepository availability,
                              UserAccountRepository accounts, OrganizationAuthorization authorization,
                              AuditEventRepository audit, NotificationOutboxRepository notifications,
                              JdbcTemplate jdbc, Clock clock,
                              OrganizationBusinessDatePolicy businessDates) {
        this.requests = requests;
        this.standbyVacancies = standbyVacancies;
        this.decisions = decisions;
        this.changes = changes;
        this.grants = grants;
        this.assignments = assignments;
        this.slots = slots;
        this.versions = versions;
        this.periods = periods;
        this.holidays = holidays;
        this.employees = employees;
        this.memberships = memberships;
        this.availability = availability;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.notifications = notifications;
        this.jdbc = jdbc;
        this.clock = clock;
        this.businessDates = businessDates;
    }

    @Transactional(readOnly = true)
    public Page<RequestView> list(String status, int page, int pageSize, Authentication actor) {
        UserAccount caller = accountFor(actor);
        Long ownEmployeeId = authorization.ownEmployeeId(actor);
        if (ownEmployeeId == null) throw new AccessDeniedException("Replacement request scope is not authorized.");
        if (!authorization.hasPermission(actor, "REPLACEMENT.READ")
                && !authorization.hasPermission(actor, "REPLACEMENT.REQUEST_OWN")
                && !authorization.hasPermission(actor, APPROVAL)
                && activeGrants(caller.getId(), businessDates.today()).isEmpty()) {
            throw new AccessDeniedException("Replacement request read permission is required.");
        }
        if (status != null) {
            try { ReplacementRequest.Status.valueOf(status); }
            catch (IllegalArgumentException ex) {
                throw new OrganizationService.OrganizationValidationException("Unsupported replacement request status.");
            }
        }
        return requests.findVisible(status, ownEmployeeId, caller.getId(), PageRequest.of(page, pageSize))
                .map(this::view);
    }

    @Transactional
    public RequestView create(long assignmentId, String reason, String idempotencyKey, Authentication actor) {
        validateIdempotencyKey(idempotencyKey);
        if (!authorization.hasPermission(actor, "REPLACEMENT.REQUEST_OWN")) {
            throw new AccessDeniedException("Own replacement-request permission is required.");
        }
        String normalizedReason = requiredText(reason, 1000, "reason");
        String fingerprint = fingerprint("replacement-request", Long.toString(assignmentId), normalizedReason);
        UserAccount requester = accountFor(actor);
        ReplacementRequest prior = requests.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (prior != null) {
            if (!prior.getRequesterUserAccountId().equals(requester.getId())
                    || !prior.getOriginalAssignmentId().equals(assignmentId)
                    || (prior.getRequestFingerprint() != null
                    && !prior.getRequestFingerprint().equals(fingerprint))) {
                throw new OrganizationService.InvalidOrganizationState("Idempotency key was already used for a different request.");
            }
            return view(prior);
        }
        Assignment original = assignments.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Published assignment not found."));
        RosterSlot originalSlot = slots.findById(original.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment slot not found."));
        RosterVersion version = versions.findByIdForUpdate(original.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        if (original.getStatus() != Assignment.Status.PUBLISHED
                || originalSlot.getSlotType() != RosterSlot.Type.PRIMARY
                || version.getStatus() != RosterVersion.Status.PUBLISHED) {
            throw new OrganizationService.InvalidOrganizationState("Replacement requests require a Primary assignment in a published roster.");
        }
        if (!Objects.equals(requester.getEmployeeId(), original.getEmployeeId())) {
            throw new AccessDeniedException("Employees may request replacement only for their own assignment.");
        }
        if (requests.existsByOriginalAssignmentIdAndRequestStatusIn(original.getId(), OPEN_STATUSES)) {
            throw new OrganizationService.InvalidOrganizationState("An open replacement request already exists for this assignment.");
        }
        Holiday holiday = holidays.findById(original.getHolidayId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment holiday not found."));
        LocalDate holidayDate = holidayDateSnapshot(version.getId(), holiday.getId());
        if (holidayDate.isBefore(businessDates.today())) {
            throw new OrganizationService.OrganizationValidationException(
                    "Past holiday assignments cannot be submitted for replacement.");
        }
        Long standbyAssignmentId = suggestedStandby(version.getId(), holiday, holidayDate, original.getId());
        List<CandidateView> candidates = candidateViews(original, version, originalSlot, holiday,
                holidayDate, standbyAssignmentId);
        boolean staffingGap = candidates.stream().noneMatch(c -> c.eligible() && c.available());
        Instant now = clock.instant();
        ReplacementRequest.Status initialStatus = staffingGap
                ? ReplacementRequest.Status.UNRESOLVED_STAFFING_GAP
                : ReplacementRequest.Status.AWAITING_MANAGER_DECISION;
        ReplacementRequest request = requests.saveAndFlush(new ReplacementRequest(original.getId(),
                requester.getId(), original.getEmployeeId(), standbyAssignmentId, normalizedReason,
                initialStatus, idempotencyKey, fingerprint, now));
        if (!hasUnconflictedApprover(request, holidayDate)) {
            enqueue(null, "REPLACEMENT_ESCALATION", request.getId(),
                    "replacement-escalation-" + request.getId(), "REPLACEMENT_ESCALATION",
                    "A replacement request has no unconflicted authorized approver.");
        } else {
            enqueueApproverNotifications(request, holidayDate);
        }
        enqueue(requester, "REPLACEMENT_REQUESTED", request.getId(),
                "replacement-request-" + request.getId() + "-requester",
                "REPLACEMENT_REQUESTED", "Replacement request submitted.");
        if (staffingGap) {
            enqueue(null, "REPLACEMENT_STAFFING_GAP", request.getId(),
                    "replacement-gap-" + request.getId(), "REPLACEMENT_STAFFING_GAP",
                    "No eligible and available replacement candidate currently exists.");
        }
        audit(requester.getId(), "REPLACEMENT_REQUESTED", request.getId(), null,
                "assignmentId=" + original.getId() + ";employeeId=" + original.getEmployeeId()
                        + ";status=" + initialStatus.name(), normalizedReason, now);
        return view(request);
    }

    @Transactional(readOnly = true)
    public Page<CandidateView> candidates(long requestId, int page, int pageSize, Authentication actor) {
        requireManagerApproverRole(actor);
        ReplacementRequest request = visibleRequest(requestId, actor);
        UserAccount account = accountFor(actor);
        Assignment original = assignment(request.getOriginalAssignmentId());
        RosterSlot slot = slot(original);
        RosterVersion version = versions.findById(original.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        Holiday holiday = holidays.findById(original.getHolidayId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment holiday not found."));
        LocalDate holidayDate = holidayDateSnapshot(version.getId(), holiday.getId());
        if (holidayDate.isBefore(businessDates.today())) {
            throw new OrganizationService.OrganizationValidationException(
                    "Past holiday assignments cannot be submitted for replacement.");
        }
        requireActiveApprovalGrant(account, request, holidayDate, false, null);
        Long standby = request.getSuggestedStandbyAssignmentId();
        List<CandidateView> result = candidateViews(original, version, slot, holiday, holidayDate, standby);
        int from = Math.min(page * pageSize, result.size());
        int to = Math.min(from + pageSize, result.size());
        return new org.springframework.data.domain.PageImpl<>(result.subList(from, to),
                PageRequest.of(page, pageSize), result.size());
    }

    @Transactional
    public RequestView decide(long requestId, DecisionInput input, String ifMatch,
                              String idempotencyKey, Authentication actor) {
        requireManagerApproverRole(actor);
        validateIdempotencyKey(idempotencyKey);
        if (input == null) {
            throw new OrganizationService.OrganizationValidationException("A decision payload is required.");
        }
        String reason = requiredText(input.reason(), 1000, "reason");
        String fingerprint = fingerprint("replacement-decision", Long.toString(requestId),
                input.decision() == null ? null : input.decision().name(),
                input.replacementEmployeeId() == null ? null : input.replacementEmployeeId().toString(),
                reason);
        ReplacementDecision priorDecision = decisions.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (priorDecision != null) {
            if (!priorDecision.getReplacementRequestId().equals(requestId)
                    || (priorDecision.getDecisionFingerprint() != null
                    && !priorDecision.getDecisionFingerprint().equals(fingerprint))) {
                throw new OrganizationService.InvalidOrganizationState("Idempotency key was used for another decision.");
            }
            ReplacementRequest priorRequest = requests.findById(requestId)
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement request not found."));
            UserAccount replayActor = accountFor(actor);
            if (!priorDecision.getApproverUserAccountId().equals(replayActor.getId())) {
                throw new AccessDeniedException("Only the original approver may replay this decision.");
            }
            Assignment priorAssignment = assignment(priorRequest.getOriginalAssignmentId());
            Holiday priorHoliday = holidays.findById(priorAssignment.getHolidayId())
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment holiday not found."));
            requireActiveApprovalGrant(replayActor, priorRequest,
                    holidayDateSnapshot(priorAssignment.getRosterVersionId(), priorAssignment.getHolidayId()), true,
                    priorDecision.getSelectedReplacementEmployeeId());
            return view(priorRequest);
        }
        ReplacementRequest request = requests.findByIdForUpdate(requestId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement request not found."));
        requireVersion(ifMatch, request.getRowVersion());
        if (!OPEN_STATUSES.contains(request.getStatus().name())) {
            throw new OrganizationService.InvalidOrganizationState("Replacement request has already been resolved.");
        }
        UserAccount approver = accountFor(actor);
        Assignment original = assignments.findByIdForUpdate(request.getOriginalAssignmentId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Original assignment not found."));
        RosterSlot oldSlot = slot(original);
        Holiday holiday = holidays.findById(original.getHolidayId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment holiday not found."));
        RosterVersion parent = versions.findByIdForUpdate(original.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        LocalDate holidayDate = holidayDateSnapshot(parent.getId(), holiday.getId());
        if (parent.getStatus() != RosterVersion.Status.PUBLISHED || original.getStatus() != Assignment.Status.PUBLISHED
                || oldSlot.getSlotType() != RosterSlot.Type.PRIMARY) {
            throw new OrganizationService.InvalidOrganizationState("The original assignment is no longer effective.");
        }
        requireVersionCurrent(request, parent);
        if (approver.getId().equals(request.getRequesterUserAccountId())
                || approver.getEmployeeId().equals(request.getRequestedForEmployeeId())) {
            throw new AccessDeniedException("The requester and affected assignee are recused from this decision.");
        }
        ReplacementDecision.Value decision = input.decision();
        Long replacementEmployeeId = input.replacementEmployeeId();
        if (decision == null) throw new OrganizationService.OrganizationValidationException("A decision is required.");
        if (decision == ReplacementDecision.Value.REJECTED && replacementEmployeeId != null) {
            throw new OrganizationService.OrganizationValidationException("A rejected decision must not select a replacement employee.");
        }
        List<CandidateView> candidates = decision == ReplacementDecision.Value.APPROVED
                ? candidateViews(original, parent, oldSlot, holiday, holidayDate, request.getSuggestedStandbyAssignmentId())
                : List.of();
        if (decision == ReplacementDecision.Value.APPROVED && replacementEmployeeId == null) {
            replacementEmployeeId = candidates.stream()
                    .filter(c -> c.suggestedStandby() && c.eligible() && c.available())
                    .map(CandidateView::employeeId)
                    .findFirst()
                    .orElseThrow(() -> new OrganizationService.OrganizationValidationException(
                            "No eligible and available Standby employee is available for immediate promotion."));
        }
        ApprovalAuthorityGrant authorityGrant = requireActiveApprovalGrant(approver, request,
                holidayDate, true, replacementEmployeeId);
        Instant now = clock.instant();
        String oldStatus = request.getStatus().name();
        RosterVersion effectiveVersion = parent;
        Long selectedEmployeeId = null;
        String validation;
        if (decision == ReplacementDecision.Value.APPROVED) {
            final Long targetEmployeeId = replacementEmployeeId;
            CandidateView selected = candidates.stream()
                    .filter(c -> c.employeeId().equals(targetEmployeeId))
                    .findFirst().orElseThrow(() ->
                            new OrganizationService.OrganizationValidationException("Selected employee is not a valid replacement candidate."));
            if (!selected.eligible() || !selected.available()) {
                throw new OrganizationService.OrganizationValidationException("Replacement candidate is no longer eligible and available.");
            }
            if (selected.suggestedStandby()) {
                effectiveVersion = createStandbyPromotionRevision(request, original, parent,
                        replacementEmployeeId, approver, now, reason);
                validation = "Designated Standby employee was immediately promoted to Primary and the updated roster was published.";
            } else {
                effectiveVersion = publishReplacementRevision(request, original, oldSlot, parent,
                        replacementEmployeeId, approver, now, reason);
                validation = "Eligibility, availability, same-holiday uniqueness, approver grant and recusal were revalidated.";
            }
            request.decide(ReplacementRequest.Status.APPROVED, replacementEmployeeId, now);
            selectedEmployeeId = replacementEmployeeId;
        } else {
            request.decide(ReplacementRequest.Status.REJECTED, null, now);
            validation = "Approver grant, scope, request status and recusal were revalidated; original assignment remains unchanged.";
        }
        decisions.saveAndFlush(new ReplacementDecision(request.getId(), decision, approver.getId(),
                authorityGrant.getId(), selectedEmployeeId, reason, validation, effectiveVersion.getId(),
                idempotencyKey, fingerprint, now));
        audit(approver.getId(), "REPLACEMENT_" + decision.name(), request.getId(),
                "status=" + oldStatus + ";assignmentId=" + original.getId(),
                "selectedEmployeeId=" + selectedEmployeeId + ";versionId=" + effectiveVersion.getId(),
                reason, now);
        enqueueRequesterDecision(request, decision, now);
        if (selectedEmployeeId != null) {
            accounts.findByEmployeeId(selectedEmployeeId).ifPresent(candidate ->
                    enqueue(candidate, "REPLACEMENT_APPROVED", request.getId(),
                            "replacement-approved-" + request.getId() + "-employee-" + candidate.getId(),
                            "REPLACEMENT_APPROVED", "You were selected as the approved replacement."));
        }
        return view(request);
    }

    private RosterVersion createStandbyPromotionRevision(ReplacementRequest request, Assignment original,
            RosterVersion parent, Long employeeId, UserAccount approver, Instant now, String reason) {
        Long standbyAssignmentId = request.getSuggestedStandbyAssignmentId();
        if (standbyAssignmentId == null) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The replacement request has no designated Standby assignment to promote.");
        }
        Assignment standby = assignments.findByIdForUpdate(standbyAssignmentId)
                .orElseThrow(() -> new OrganizationService.InvalidOrganizationState(
                        "The designated Standby assignment is no longer available."));
        RosterSlot standbySlot = slots.findById(standby.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.InvalidOrganizationState(
                        "The designated Standby slot is no longer available."));
        if (!standby.getRosterVersionId().equals(parent.getId())
                || standby.getStatus() != Assignment.Status.PUBLISHED
                || standbySlot.getSlotType() != RosterSlot.Type.STANDBY
                || !standby.getEmployeeId().equals(employeeId)) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The selected employee is no longer the designated Standby for the current published roster.");
        }

        RosterPeriod period = periods.findByIdForUpdate(parent.getRosterPeriodId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        requireVersionCurrent(request, parent);
        String revisionReason = "Approved replacement " + request.getRequestCode()
                + "; Standby promotion requires manual vacancy resolution: " + reason;
        if (revisionReason.length() > 1000) revisionReason = revisionReason.substring(0, 1000);
        RosterVersion child = versions.saveAndFlush(new RosterVersion(period.getId(),
                versions.countByRosterPeriodId(period.getId()) + 1, parent.getId(), revisionReason,
                approver.getId(), now));
        jdbc.update("""
                insert into roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot,
                     holiday_name_snapshot, primary_count, standby_count, is_cancelled, snapshot_at_utc)
                select ?, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                       primary_count, standby_count, is_cancelled, ?
                from roster_holiday_requirement_snapshot where roster_version_id = ?
                """, child.getId(), LocalDateTime.ofInstant(now, ZoneOffset.UTC), parent.getId());

        List<RosterSlot> sourceSlots = slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(parent.getId());
        List<RosterSlot> childSlots = slots.saveAllAndFlush(sourceSlots.stream()
                .map(slot -> new RosterSlot(child.getId(), slot.getHolidayId(), slot.getSlotType(),
                        slot.getSlotNumber(), now)).toList());
        Map<Long, RosterSlot> childSlotBySourceId = new HashMap<>();
        for (int i = 0; i < sourceSlots.size(); i++) {
            childSlotBySourceId.put(sourceSlots.get(i).getId(), childSlots.get(i));
        }

        List<Assignment> childAssignments = new ArrayList<>();
        Assignment replacement = null;
        for (Assignment source : assignments.findByRosterVersionIdOrderById(parent.getId())) {
            if (source.getStatus() != Assignment.Status.PUBLISHED
                    && source.getStatus() != Assignment.Status.CURRENT) continue;
            RosterSlot sourceSlot = slots.findById(source.getRosterSlotId())
                    .orElseThrow(() -> new OrganizationService.InvalidOrganizationState(
                            "A published roster slot is missing."));
            RosterSlot childSlot = childSlotBySourceId.get(sourceSlot.getId());
            if (source.getId().equals(original.getId())) {
                replacement = new Assignment(childSlot.getId(), child.getId(), source.getHolidayId(),
                        employeeId, Assignment.Origin.REPLACEMENT, approver.getId(), null,
                        source.getId(), reason, now);
                replacement.publish(now);
                childAssignments.add(replacement);
            } else if (source.getId().equals(standbyAssignmentId)) {
                changes.saveAndFlush(new AssignmentChange(source.getId(), null, request.getId(),
                        "STANDBY_PROMOTION", approver.getId(),
                        "Designated Standby employee promoted to Primary; the Standby vacancy requires explicit manager resolution.",
                        child.getId(), now));
            } else {
                childAssignments.add(source.revisionCopy(childSlot.getId(), child.getId(),
                        approver.getId(), now));
            }
        }
        if (replacement == null) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The original Primary assignment could not be copied into its revision.");
        }
        assignments.saveAllAndFlush(childAssignments);
        changes.saveAndFlush(new AssignmentChange(original.getId(), replacement.getId(),
                request.getId(), approver.getId(), reason, child.getId(), now));
        child.publish(approver.getId(), now);
        parent.supersede(now);
        StandbyVacancy vacancy = standbyVacancies.saveAndFlush(new StandbyVacancy(request.getId(),
                standby.getId(), child.getId(), childSlotBySourceId.get(standby.getRosterSlotId()).getId(),
                standby.getHolidayId(), employeeId, now));
        jdbc.update("""
                insert ignore into staffing_gap
                    (roster_version_id, holiday_id, slot_type, slot_number, gap_status, reason, created_at_utc)
                values (?, ?, 'STANDBY', ?, 'OPEN', ?, ?)
                """, child.getId(), standby.getHolidayId(),
                childSlotBySourceId.get(standby.getRosterSlotId()).getSlotNumber(),
                "Standby promoted to Primary; vacant Standby position requires manager resolution.",
                LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        audit(approver.getId(), "STANDBY_PROMOTION_VACANCY_CREATED", request.getId(),
                "sourceStandbyAssignmentId=" + standby.getId(),
                "vacancyId=" + vacancy.getId() + ";draftVersionId=" + child.getId()
                        + ";status=OPEN;promotedEmployeeId=" + employeeId,
                reason, now);
        return child;
    }

    private RosterVersion publishReplacementRevision(ReplacementRequest request, Assignment original,
                                                     RosterSlot originalSlot, RosterVersion parent,
                                                     Long employeeId, UserAccount approver, Instant now,
                                                     String reason) {
        RosterPeriod period = periods.findByIdForUpdate(parent.getRosterPeriodId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        List<RosterVersion> current = versions.findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(
                period.getId(), RosterVersion.Status.PUBLISHED);
        if (current.isEmpty() || !current.getFirst().getId().equals(parent.getId())) {
            throw new OrganizationService.InvalidOrganizationState("Roster changed after the replacement request was submitted.");
        }
        String revisionReason = "Approved replacement " + request.getRequestCode() + ": " + reason;
        if (revisionReason.length() > 1000) revisionReason = revisionReason.substring(0, 1000);
        RosterVersion child = versions.saveAndFlush(new RosterVersion(period.getId(),
                versions.countByRosterPeriodId(period.getId()) + 1, parent.getId(), revisionReason,
                request.getRequesterUserAccountId(), now));
        jdbc.update("""
                insert into roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot,
                     holiday_name_snapshot, primary_count, standby_count, is_cancelled, snapshot_at_utc)
                select ?, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                       primary_count, standby_count, is_cancelled, ?
                from roster_holiday_requirement_snapshot where roster_version_id = ?
                """, child.getId(), LocalDateTime.ofInstant(now, ZoneOffset.UTC), parent.getId());

        Map<Long, RosterSlot> slotById = new HashMap<>();
        Map<Long, RosterSlot> newSlotByOldId = new HashMap<>();
        List<RosterSlot> oldSlots = slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(parent.getId());
        List<RosterSlot> newSlots = new ArrayList<>();
        for (RosterSlot old : oldSlots) {
            RosterSlot replacement = new RosterSlot(child.getId(), old.getHolidayId(),
                    old.getSlotType(), old.getSlotNumber(), now);
            newSlots.add(replacement);
            slotById.put(old.getId(), old);
        }
        newSlots = slots.saveAllAndFlush(newSlots);
        for (int i = 0; i < newSlots.size(); i++) {
            newSlotByOldId.put(oldSlots.get(i).getId(), newSlots.get(i));
        }

        List<Assignment> previousAssignments = assignments.findByRosterVersionIdOrderById(parent.getId());
        List<Assignment> copied = new ArrayList<>();
        Assignment replacementAssignment = null;
        for (Assignment previous : previousAssignments) {
            if (previous.getStatus() != Assignment.Status.PUBLISHED && previous.getStatus() != Assignment.Status.CURRENT) continue;
            RosterSlot previousSlot = slotById.get(previous.getRosterSlotId());
            if (previous.getId().equals(original.getId())) {
                RosterSlot childSlot = newSlotByOldId.get(previousSlot.getId());
                replacementAssignment = new Assignment(childSlot.getId(), child.getId(), original.getHolidayId(),
                        employeeId, Assignment.Origin.REPLACEMENT, approver.getId(), null,
                        original.getId(), reason, now);
                replacementAssignment.publish(now);
                copied.add(replacementAssignment);
                continue;
            }
            copied.add(previous.revisionCopy(newSlotByOldId.get(previousSlot.getId()).getId(), child.getId(),
                    approver.getId(), now));
        }
        if (replacementAssignment == null) {
            throw new OrganizationService.InvalidOrganizationState("The original Primary assignment could not be copied into its revision.");
        }
        assignments.saveAllAndFlush(copied);
        changes.saveAndFlush(new AssignmentChange(original.getId(), replacementAssignment.getId(),
                request.getId(), approver.getId(), reason, child.getId(), now));
        child.publish(approver.getId(), now);
        parent.supersede(now);
        return child;
    }

    private List<CandidateView> candidateViews(Assignment original, RosterVersion version, RosterSlot originalSlot,
                                               Holiday holiday, LocalDate holidayDate,
                                               Long standbyAssignmentId) {
        List<Assignment> assignedForHoliday = assignments.findByRosterVersionIdOrderById(version.getId()).stream()
                .filter(a -> a.getHolidayId().equals(holiday.getId()))
                .filter(a -> a.getStatus() == Assignment.Status.PUBLISHED || a.getStatus() == Assignment.Status.CURRENT)
                .toList();
        Set<Long> unavailable = new HashSet<>();
        for (AvailabilityRecord record : availability.findEffectiveOn(holidayDate)) {
            if (record.getAvailabilityType() == AvailabilityRecord.Type.UNAVAILABLE) unavailable.add(record.getEmployeeId());
        }
        Map<Long, Employee> employeesById = new HashMap<>();
        employees.findByStatus(Employee.Status.ACTIVE).forEach(employee -> employeesById.put(employee.getId(), employee));
        return employeesById.values().stream().map(employee -> {
            boolean standby = standbyAssignmentId != null && assignedForHoliday.stream()
                    .anyMatch(a -> a.getId().equals(standbyAssignmentId) && a.getEmployeeId().equals(employee.getId()));
            boolean withinEmployment = employee.getEmploymentStartDate() == null
                    || !employee.getEmploymentStartDate().isAfter(holidayDate)
                    && (employee.getEmploymentEndDate() == null
                    || !employee.getEmploymentEndDate().isBefore(holidayDate));
            boolean adminExcluded = isAdminEmployee(employee.getId(), holidayDate);
            boolean eligible = withinEmployment && employee.isRotationEligibleOn(holidayDate)
                    && !adminExcluded
                    && !employee.getId().equals(original.getEmployeeId());
            String exclusion = null;
            if (adminExcluded) {
                eligible = false;
                exclusion = "Administrators and Managers are excluded from Primary and Standby duty.";
            } else if (!withinEmployment || !employee.isRotationEligibleOn(holidayDate)) {
                eligible = false;
                exclusion = "Employee is not active and rotation-eligible on the holiday date.";
            } else if (employee.getId().equals(original.getEmployeeId())) {
                eligible = false;
                exclusion = "The affected assignee cannot replace themselves.";
            } else if (assignedForHoliday.stream().anyMatch(a -> a.getEmployeeId().equals(employee.getId())
                    && !(standby && a.getId().equals(standbyAssignmentId)))) {
                eligible = false;
                exclusion = "Employee is already assigned to another slot on this holiday.";
            }
            boolean available = !unavailable.contains(employee.getId());
            if (!available && exclusion == null) exclusion = "Employee declared unavailable on the holiday date.";
            return new CandidateView(employee.getId(), employee.getDisplayName(), standby,
                    eligible, available, exclusion);
        }).sorted(Comparator.comparing(CandidateView::suggestedStandby).reversed()
                .thenComparing(CandidateView::eligible, Comparator.reverseOrder())
                .thenComparing(CandidateView::available, Comparator.reverseOrder())
                .thenComparing(CandidateView::displayName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(CandidateView::employeeId))
                .toList();
    }

    private Long suggestedStandby(Long versionId, Holiday holiday, LocalDate holidayDate,
                                  Long originalAssignmentId) {
        List<Assignment> rows = assignments.findByRosterVersionIdOrderById(versionId);
        for (Assignment assignment : rows) {
            if (assignment.getId().equals(originalAssignmentId) || !assignment.getHolidayId().equals(holiday.getId())
                    || assignment.getStatus() != Assignment.Status.PUBLISHED) continue;
            RosterSlot slot = slots.findById(assignment.getRosterSlotId()).orElse(null);
            Employee employee = employees.findById(assignment.getEmployeeId()).orElse(null);
            if (slot != null && slot.getSlotType() == RosterSlot.Type.STANDBY && employee != null
                    && eligible(employee, holidayDate) && !unavailable(assignment.getEmployeeId(), holidayDate)) {
                return assignment.getId();
            }
        }
        return null;
    }

    private void requireManagerApproverRole(Authentication actor) {
        boolean allowed = authorization.hasRole(actor, "MANAGER")
                && !authorization.hasRole(actor, "ADMIN")
                && !authorization.hasRole(actor, "TEAM_LEAD")
                && !authorization.hasRole(actor, "MEMBER");
        if (!allowed) {
            throw new AccessDeniedException("Only Managers may approve or reject replacement requests.");
        }
    }

    private ApprovalAuthorityGrant requireActiveApprovalGrant(UserAccount approver, ReplacementRequest request,
                                                                LocalDate businessDate, boolean decision,
                                                                Long selectedEmployeeId) {
        if (decision && (approver.getId().equals(request.getRequesterUserAccountId())
                || approver.getEmployeeId().equals(request.getRequestedForEmployeeId())
                || (selectedEmployeeId != null && approver.getEmployeeId().equals(selectedEmployeeId)))) {
            throw new AccessDeniedException("A replacement participant cannot approve or reject this request.");
        }
        List<Long> teamIds = memberships.findEffectiveOn(businessDate).stream()
                .filter(m -> m.getEmployeeId().equals(request.getRequestedForEmployeeId()))
                .map(TeamMembership::getTeamId).toList();
        return activeGrants(approver.getId(), businessDate).stream()
                .filter(g -> g.getScopeType().equals("ORGANISATION")
                        || (g.getScopeType().equals("TEAM") && teamIds.contains(g.getTeamId())))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("An active scoped REPLACEMENT.APPROVE grant is required."));
    }

    private boolean hasUnconflictedApprover(ReplacementRequest request, LocalDate date) {
        for (ApprovalAuthorityGrant grant : grants.findAllByAuthorityCodeAndRevokedAtUtcIsNull(APPROVAL)) {
            if (date.isBefore(grant.getValidFrom()) || date.isAfter(grant.getValidTo())
                    || grant.getUserAccountId().equals(request.getRequesterUserAccountId())) continue;
            UserAccount account = accounts.findById(grant.getUserAccountId()).orElse(null);
            if (account == null || !account.isActive()
                    || account.getEmployeeId().equals(request.getRequestedForEmployeeId())) continue;
            if (grant.getScopeType().equals("ORGANISATION")) return true;
            if (grant.getScopeType().equals("TEAM") && memberships.findEffectiveOn(date).stream()
                    .anyMatch(m -> m.getEmployeeId().equals(request.getRequestedForEmployeeId())
                            && m.getTeamId().equals(grant.getTeamId()))) return true;
        }
        return false;
    }

    private List<ApprovalAuthorityGrant> activeGrants(Long accountId, LocalDate date) {
        return grants.findByUserAccountIdAndAuthorityCodeAndRevokedAtUtcIsNullAndValidFromLessThanEqualAndValidToGreaterThanEqual(
                accountId, APPROVAL, date, date);
    }

    private void enqueueApproverNotifications(ReplacementRequest request, LocalDate date) {
        Set<Long> sent = new HashSet<>();
        for (ApprovalAuthorityGrant grant : grants.findAllByAuthorityCodeAndRevokedAtUtcIsNull(APPROVAL)) {
            if (date.isBefore(grant.getValidFrom()) || date.isAfter(grant.getValidTo())
                    || grant.getUserAccountId().equals(request.getRequesterUserAccountId())) continue;
            UserAccount account = accounts.findById(grant.getUserAccountId()).orElse(null);
            if (account == null || !account.isActive()
                    || account.getEmployeeId().equals(request.getRequestedForEmployeeId())) continue;
            boolean inScope = grant.getScopeType().equals("ORGANISATION")
                    || (grant.getScopeType().equals("TEAM") && memberships.findEffectiveOn(date).stream()
                    .anyMatch(m -> m.getEmployeeId().equals(request.getRequestedForEmployeeId())
                            && m.getTeamId().equals(grant.getTeamId())));
            if (inScope && sent.add(account.getId())) {
                enqueue(account, "REPLACEMENT_REQUESTED", request.getId(),
                        "replacement-request-" + request.getId() + "-approver-" + account.getId(),
                        "REPLACEMENT_REQUESTED", "A replacement request awaits an authorized decision.");
            }
        }
    }

    private void enqueueRequesterDecision(ReplacementRequest request, ReplacementDecision.Value decision, Instant now) {
        accounts.findById(request.getRequesterUserAccountId()).ifPresent(account ->
                enqueue(account, "REPLACEMENT_" + decision.name(), request.getId(),
                        "replacement-decision-" + request.getId() + "-requester",
                        "REPLACEMENT_" + decision.name(), "Your replacement request was " + decision.name().toLowerCase() + "."));
    }

    private void enqueue(UserAccount recipient, String eventType, Long aggregateId,
                         String eventKey, String template, String message) {
        Instant now = clock.instant();
        notifications.append(eventKey, eventType, "REPLACEMENT_REQUEST", aggregateId,
                recipient == null ? null : recipient.getId(), null,
                recipient == null ? null : recipient.getEmail(), template, message,
                "PENDING", (short) 0, null,
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), LocalDateTime.ofInstant(now, ZoneOffset.UTC));
    }

    private RequestView view(ReplacementRequest request) {
        Assignment assignment = assignment(request.getOriginalAssignmentId());
        RosterSlot slot = slot(assignment);
        Holiday holiday = holidays.findById(assignment.getHolidayId()).orElse(null);
        UserAccount requester = accounts.findById(request.getRequesterUserAccountId()).orElse(null);
        Employee requestedFor = employees.findById(request.getRequestedForEmployeeId()).orElse(null);
        Employee selected = request.getSelectedReplacementEmployeeId() == null ? null
                : employees.findById(request.getSelectedReplacementEmployeeId()).orElse(null);
        List<DecisionView> decisionViews = decisions.findByReplacementRequestIdOrderByDecidedAtUtcAsc(request.getId())
                .stream().map(this::decisionView).toList();
        return new RequestView(request.getId(), request.getRequestCode(), request.getOriginalAssignmentId(),
                request.getRequestedForEmployeeId(), request.getRequesterUserAccountId(),
                requester == null ? null : employeeDisplayName(requester.getEmployeeId()),
                requestedFor == null ? null : requestedFor.getDisplayName(), assignment.getHolidayId(),
                holiday == null ? null : holidayDateSnapshot(assignment.getRosterVersionId(),
                        assignment.getHolidayId()), slot.getSlotType().name(), slot.getSlotNumber(),
                request.getRequestReason(), request.getStatus().name(), request.getSuggestedStandbyAssignmentId(),
                request.getSelectedReplacementEmployeeId(), selected == null ? null : selected.getDisplayName(),
                request.getSubmittedAtUtc(), request.getResolvedAtUtc(), request.getRowVersion(),
                request.getStatus() == ReplacementRequest.Status.UNRESOLVED_STAFFING_GAP, decisionViews,
                standbyVacancies.findByReplacementRequestId(request.getId())
                        .map(StandbyVacancy::getId).orElse(null),
                standbyVacancies.findByReplacementRequestId(request.getId())
                        .map(vacancy -> vacancy.getStatus().name()).orElse(null));
    }

    private DecisionView decisionView(ReplacementDecision decision) {
        UserAccount approver = accounts.findById(decision.getApproverUserAccountId()).orElse(null);
        Employee approverEmployee = approver == null ? null : employees.findById(approver.getEmployeeId()).orElse(null);
        Employee selected = decision.getSelectedReplacementEmployeeId() == null ? null
                : employees.findById(decision.getSelectedReplacementEmployeeId()).orElse(null);
        return new DecisionView(decision.getDecision().name(), decision.getApproverUserAccountId(),
                approverEmployee == null ? null : approverEmployee.getDisplayName(),
                decision.getSelectedReplacementEmployeeId(), selected == null ? null : selected.getDisplayName(),
                decision.getDecisionReason(), decision.getValidationResult(),
                decision.getRosterVersionIdAtDecision(), decision.getDecidedAtUtc());
    }

    private ReplacementRequest visibleRequest(long id, Authentication actor) {
        UserAccount account = accountFor(actor);
        Long own = authorization.ownEmployeeId(actor);
        ReplacementRequest request = requests.findById(id)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement request not found."));
        if (Objects.equals(own, request.getRequestedForEmployeeId())
                || account.getId().equals(request.getRequesterUserAccountId())) return request;
        Assignment assignment = assignment(request.getOriginalAssignmentId());
        Holiday holiday = holidays.findById(assignment.getHolidayId()).orElseThrow();
        requireActiveApprovalGrant(account, request,
                holidayDateSnapshot(assignment.getRosterVersionId(), assignment.getHolidayId()), false, null);
        return request;
    }

    private void requireVersionCurrent(ReplacementRequest request, RosterVersion version) {
        List<RosterVersion> latest = versions.findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(
                version.getRosterPeriodId(), RosterVersion.Status.PUBLISHED);
        if (latest.isEmpty() || !latest.getFirst().getId().equals(version.getId())) {
            throw new OrganizationService.InvalidOrganizationState("The published roster version changed; this request is stale.");
        }
    }

    private boolean eligible(Employee employee, LocalDate date) {
        return employee.getStatus() == Employee.Status.ACTIVE
                && (employee.getEmploymentStartDate() == null || !employee.getEmploymentStartDate().isAfter(date))
                && (employee.getEmploymentEndDate() == null || !employee.getEmploymentEndDate().isBefore(date))
                && employee.isRotationEligibleOn(date)
                && !isAdminEmployee(employee.getId(), date);
    }

    private boolean isAdminEmployee(long employeeId, LocalDate date) {
        if (jdbc == null) {
            return false;
        }
        Integer count = jdbc.queryForObject("""
                select count(*) from user_account ua
                join user_role_assignment ura on ura.user_account_id = ua.id
                join app_role r on r.id = ura.role_id
                where ua.employee_id = ?
                  and r.role_code in ('ADMIN', 'MANAGER')
                  and ura.valid_from <= ?
                  and (ura.valid_to is null or ura.valid_to >= ?)
                """, Integer.class, employeeId, java.sql.Date.valueOf(date), java.sql.Date.valueOf(date));
        return count != null && count > 0;
    }

    private boolean unavailable(Long employeeId, LocalDate date) {
        return availability.findEffectiveOn(date).stream().anyMatch(record ->
                record.getEmployeeId().equals(employeeId)
                        && record.getAvailabilityType() == AvailabilityRecord.Type.UNAVAILABLE);
    }

    private Assignment assignment(Long id) {
        return assignments.findById(id).orElseThrow(
                () -> new OrganizationService.OrganizationNotFound("Assignment not found."));
    }

    private RosterSlot slot(Assignment assignment) {
        return slots.findById(assignment.getRosterSlotId()).orElseThrow(
                () -> new OrganizationService.OrganizationNotFound("Assignment slot not found."));
    }

    private String employeeDisplayName(Long employeeId) {
        return employees.findById(employeeId).map(Employee::getDisplayName).orElse(null);
    }

    private LocalDate holidayDateSnapshot(long versionId, long holidayId) {
        return jdbc.query("""
                select holiday_date_snapshot
                from roster_holiday_requirement_snapshot
                where roster_version_id = ? and holiday_id = ?
                """, rs -> {
            if (!rs.next()) throw new OrganizationService.OrganizationNotFound(
                    "Roster holiday snapshot not found.");
            return rs.getDate(1).toLocalDate();
        }, versionId, holidayId);
    }

    private UserAccount accountFor(Authentication actor) {
        if (actor == null || !actor.isAuthenticated()) throw new AccessDeniedException("Authentication is required.");
        return accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
    }

    private void audit(Long actorId, String action, Long requestId, String before, String after,
                       String reason, Instant now) {
        LocalDateTime at = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        audit.append(actorId, "USER", action, "REPLACEMENT_REQUEST", requestId, at,
                reason, null, before, after, "REPLACEMENT", at);
    }

    private static String requiredText(String value, int maxLength, String field) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new OrganizationService.OrganizationValidationException(
                    field + " is required and must be at most " + maxLength + " characters.");
        }
        return value.trim();
    }

    private static String fingerprint(String... parts) {
        StringBuilder canonical = new StringBuilder();
        for (String part : parts) {
            if (part == null) {
                canonical.append("-1:");
            } else {
                canonical.append(part.length()).append(':').append(part);
            }
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required for idempotency fingerprints.", ex);
        }
    }

    private static void validateIdempotencyKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new OrganizationService.OrganizationValidationException(
                    "Idempotency-Key must contain 8 to 128 characters.");
        }
    }

    private static void requireVersion(String supplied, long actual) {
        if (supplied == null || !supplied.replace("\"", "").equals(Long.toString(actual))) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
    }

    public record DecisionInput(ReplacementDecision.Value decision, Long replacementEmployeeId, String reason) { }
    public record CandidateView(Long employeeId, String displayName, boolean suggestedStandby,
                                boolean eligible, boolean available, String exclusionReason) { }
    public record DecisionView(String decision, Long approverUserAccountId, String approverDisplayName,
                               Long selectedReplacementEmployeeId, String selectedReplacementDisplayName,
                               String decisionReason, String validationResult, Long rosterVersionIdAtDecision,
                               Instant decidedAtUtc) { }
    public record RequestView(Long id, String requestCode, Long originalAssignmentId,
                              Long requestedForEmployeeId, Long requesterUserAccountId,
                              String requesterDisplayName, String requestedForDisplayName, Long holidayId,
                              LocalDate holidayDate, String slotType, int slotNumber, String requestReason,
                              String status, Long suggestedStandbyAssignmentId,
                              Long selectedReplacementEmployeeId, String selectedReplacementDisplayName,
                              Instant submittedAtUtc, Instant resolvedAtUtc, long rowVersion,
                              boolean staffingGap, List<DecisionView> decisions,
                              Long standbyVacancyId, String standbyVacancyStatus) { }
}
