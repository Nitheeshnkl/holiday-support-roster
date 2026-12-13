package com.holidayroster.roster.application;

import com.holidayroster.calendar.application.RecurringHolidayPolicy;
import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.availability.domain.AvailabilityRecord;
import com.holidayroster.availability.infrastructure.AvailabilityRepository;
import com.holidayroster.calendar.domain.Holiday;
import com.holidayroster.calendar.infrastructure.HolidayRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.Employee;
import com.holidayroster.organization.domain.TeamMembership;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.EmployeeRepository;
import com.holidayroster.organization.infrastructure.TeamMembershipRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.notification.infrastructure.NotificationOutboxRepository;
import com.holidayroster.roster.domain.Assignment;
import com.holidayroster.roster.domain.AssignmentExplanation;
import com.holidayroster.roster.domain.GenerationRun;
import com.holidayroster.roster.domain.RosterPeriod;
import com.holidayroster.roster.domain.RosterSlot;
import com.holidayroster.roster.domain.RosterVersion;
import com.holidayroster.roster.infrastructure.AssignmentExplanationRepository;
import com.holidayroster.roster.infrastructure.AssignmentRepository;
import com.holidayroster.roster.infrastructure.GenerationRunRepository;
import com.holidayroster.roster.infrastructure.RosterPeriodRepository;
import com.holidayroster.roster.infrastructure.RosterSlotRepository;
import com.holidayroster.roster.infrastructure.RosterVersionRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Core roster lifecycle service managing roster periods, deterministic assignment generation,
 * existing-holiday reconciliation, roster publication, version revisions, and decision explanations.
 */
@Service
public class RosterService {
    private static final String ALGORITHM_VERSION = "deterministic-branch-bound-1";
    private static final String POLICY_VERSION = "1";
    private static final int SEARCH_NODE_LIMIT = 25_000;
    private static final long SEARCH_TIME_LIMIT_MILLIS = 1_500L;
    private final RosterPeriodRepository periods;
    private final RosterVersionRepository versions;
    private final RosterSlotRepository slots;
    private final AssignmentRepository assignments;
    private final GenerationRunRepository runs;
    private final HolidayRepository holidays;
    private final EmployeeRepository employees;
    private final TeamMembershipRepository memberships;
    private final AvailabilityRepository availability;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final NotificationOutboxRepository notificationOutbox;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final OrganizationBusinessDatePolicy businessDates;
    private final AssignmentExplanationRepository assignmentExplanations;

    public RosterService(RosterPeriodRepository periods, RosterVersionRepository versions,
                         RosterSlotRepository slots, AssignmentRepository assignments,
                         GenerationRunRepository runs, HolidayRepository holidays,
                         EmployeeRepository employees, TeamMembershipRepository memberships,
                         AvailabilityRepository availability, UserAccountRepository accounts,
                         OrganizationAuthorization authorization, AuditEventRepository audit,
                         NotificationOutboxRepository notificationOutbox,
                         JdbcTemplate jdbc, Clock clock,
                         OrganizationBusinessDatePolicy businessDates) {
        this(periods, versions, slots, assignments, runs, holidays, employees, memberships,
                availability, accounts, authorization, audit, notificationOutbox, jdbc, clock,
                businessDates, null);
    }

    @Autowired
    public RosterService(RosterPeriodRepository periods, RosterVersionRepository versions,
                         RosterSlotRepository slots, AssignmentRepository assignments,
                         GenerationRunRepository runs, HolidayRepository holidays,
                         EmployeeRepository employees, TeamMembershipRepository memberships,
                         AvailabilityRepository availability, UserAccountRepository accounts,
                         OrganizationAuthorization authorization, AuditEventRepository audit,
                         NotificationOutboxRepository notificationOutbox,
                         JdbcTemplate jdbc, Clock clock,
                         OrganizationBusinessDatePolicy businessDates,
                         AssignmentExplanationRepository assignmentExplanations) {
        this.periods = periods;
        this.versions = versions;
        this.slots = slots;
        this.assignments = assignments;
        this.runs = runs;
        this.holidays = holidays;
        this.employees = employees;
        this.memberships = memberships;
        this.availability = availability;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.notificationOutbox = notificationOutbox;
        this.jdbc = jdbc;
        this.clock = clock;
        this.businessDates = businessDates;
        this.assignmentExplanations = assignmentExplanations;
    }

    @Transactional(readOnly = true)
    public Page<RosterPeriod> listPeriods(int page, int pageSize, Authentication actor) {
        requireRosterRead(actor);
        return periods.findAll(PageRequest.of(page, pageSize));
    }

    @Transactional
    public RosterPeriod createPeriod(String code, String name, LocalDate start, LocalDate end,
                                     Authentication actor) {
        return createPeriod(code, name, start, end, null, false, actor);
    }

    @Transactional
    public RosterPeriod createPeriod(String code, String name, LocalDate start, LocalDate end,
                                     List<Long> holidayIds, boolean requireHolidays, Authentication actor) {
        return createPeriod(code, name, start, end, holidayIds, null, requireHolidays, actor);
    }

    @Transactional
    public RosterPeriod createPeriod(String code, String name, LocalDate start, LocalDate end,
                                     List<Long> holidayIds, List<LocalDate> recurringHolidayDates,
                                     boolean requireHolidays, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.GENERATE");
        String resolvedCode = (code == null || code.isBlank())
                ? generateUniquePeriodCode(start)
                : code.trim();
        if (periods.existsByPeriodCodeIgnoreCase(resolvedCode)) {
            throw new OrganizationService.OrganizationValidationException("A roster period with this code already exists.");
        }
        if (start != null && end != null && !end.isBefore(start)) {
            List<RosterPeriod> overlapping = periods.findOverlappingPeriods(start, end);
            if (overlapping != null && !overlapping.isEmpty()) {
                String details = overlapping.stream()
                        .map(p -> p.getPeriodCode() + " (" + p.getStartDate() + " to " + p.getEndDate() + ")")
                        .collect(java.util.stream.Collectors.joining(", "));
                throw new OrganizationService.OrganizationValidationException(
                        "Roster period dates overlap existing period(s): " + details + ".");
            }
            if (periods.existsOverlappingPeriod(start, end)) {
                throw new OrganizationService.OrganizationValidationException(
                        "Roster period dates must not overlap another roster period.");
            }
        }
        Instant now = clock.instant();
        RosterPeriod period;
        try {
            period = periods.saveAndFlush(new RosterPeriod(resolvedCode, name, start, end, now));
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            if (code == null || code.isBlank()) {
                resolvedCode = generateUniquePeriodCodeWithSuffix(start);
                period = periods.saveAndFlush(new RosterPeriod(resolvedCode, name, start, end, now));
            } else {
                throw new OrganizationService.OrganizationValidationException("A roster period with this code already exists.");
            }
        } catch (IllegalArgumentException ex) {
            throw new OrganizationService.OrganizationValidationException(ex.getMessage());
        }
        List<Long> combinedHolidayIds = new ArrayList<>();
        if (holidayIds != null) {
            combinedHolidayIds.addAll(holidayIds);
        }
        if (recurringHolidayDates != null && !recurringHolidayDates.isEmpty()) {
            for (LocalDate recurringDate : recurringHolidayDates.stream().distinct().sorted().toList()) {
                if (recurringDate.isBefore(period.getStartDate()) || recurringDate.isAfter(period.getEndDate())) {
                    throw new OrganizationService.OrganizationValidationException(
                            "Recurring holiday date " + recurringDate + " is outside the roster period dates.");
                }
                if (!RecurringHolidayPolicy.isRecurringHoliday(recurringDate)) {
                    throw new OrganizationService.OrganizationValidationException(
                            "Date " + recurringDate + " does not match the recurring Sunday/2nd/4th Saturday policy.");
                }
                Holiday existing = holidays.findByHolidayDate(recurringDate).orElse(null);
                if (existing != null) {
                    if (existing.getStatus() != Holiday.Status.ACTIVE) {
                        throw new OrganizationService.OrganizationValidationException(
                                "Holiday on " + recurringDate + " already exists with status " + existing.getStatus() + ".");
                    }
                    combinedHolidayIds.add(existing.getId());
                } else {
                    String classification = RecurringHolidayPolicy.classification(recurringDate);
                    Holiday createdHoliday = holidays.saveAndFlush(new Holiday(
                            RecurringHolidayPolicy.displayName(recurringDate),
                            "Confirmed from recurring weekend rule (" + classification + ") during period creation.",
                            classification,
                            recurringDate,
                            1,
                            1,
                            null,
                            null,
                            Holiday.Status.ACTIVE,
                            now));
                    combinedHolidayIds.add(createdHoliday.getId());
                }
            }
        }
        List<Holiday> toAssociate = resolveHolidaysForPeriod(
                period,
                (holidayIds == null && (recurringHolidayDates == null || recurringHolidayDates.isEmpty()))
                        ? null : combinedHolidayIds,
                requireHolidays);
        savePeriodHolidayAssociations(period.getId(), toAssociate, now);
        appendAudit(actor, "ROSTER_PERIOD_CREATED", "ROSTER_PERIOD", period.getId(), null,
                "periodCode=" + period.getPeriodCode() + ";holidayCount=" + toAssociate.size());
        return period;
    }

    @Transactional
    public List<RosterVersion> rerunAndPublishAfterHolidayChange(Authentication actor) {
        return rerunAndPublishAfterHolidayChange(actor, Map.of());
    }

    @Transactional
    public List<RosterVersion> rerunAndPublishAfterHolidayChange(
            Authentication actor, Map<Long, List<Long>> manualAssignments) {
        return rerunAndPublishAfterHolidayChange(actor, manualAssignments, Map.of());
    }

    @Transactional
    public List<RosterVersion> rerunAndPublishAfterHolidayChange(
            Authentication actor, Map<Long, List<Long>> manualAssignments,
            Map<Long, Long> manualTeamIds) {
        requireOrganizationPermission(actor, "ROSTER.GENERATE");
        List<RosterPeriod> candidates = periods.findAll().stream()
                .filter(period -> period.getStatus() != RosterPeriod.Status.CLOSED)
                .toList();
        if (candidates.isEmpty()) {
            List<Holiday> active = holidays.findAll().stream()
                    .filter(holiday -> holiday.getStatus() == Holiday.Status.ACTIVE)
                    .sorted(Comparator.comparing(Holiday::getHolidayDate))
                    .toList();
            if (active.isEmpty()) return List.of();
            LocalDate start = active.getFirst().getHolidayDate();
            LocalDate end = active.getLast().getHolidayDate();
            String code;
            int suffix = 1;
            do {
                code = "AUTO-" + String.format(java.util.Locale.ROOT, "%04d", suffix++);
            } while (periods.existsByPeriodCodeIgnoreCase(code));
            RosterPeriod created = createPeriod(code, "Automatic Roster", start, end,
                    active.stream().map(Holiday::getId).toList(), true, actor);
            candidates = List.of(created);
        }

        List<RosterVersion> published = new ArrayList<>();
        Instant syncNow = clock.instant();
        for (RosterPeriod period : candidates) {
            syncRecurringHolidaysForPeriod(period, syncNow);
            if (jdbc != null) {
                jdbc.update("""
                        insert ignore into roster_period_holiday (roster_period_id, holiday_id, created_at_utc)
                        select ?, h.id, ?
                        from holiday h
                        where h.status = 'ACTIVE'
                          and h.holiday_date between ? and ?
                        """, period.getId(), LocalDateTime.ofInstant(syncNow, ZoneOffset.UTC),
                        Date.valueOf(period.getStartDate()), Date.valueOf(period.getEndDate()));
            }
            if (loadAssociatedActiveHolidays(period).isEmpty()) continue;
            Map<Long, List<Long>> mergedManual = new LinkedHashMap<>();
            if (manualAssignments != null) mergedManual.putAll(manualAssignments);
            RosterVersion currentPublished = versions
                    .findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(period.getId(), RosterVersion.Status.PUBLISHED)
                    .stream().findFirst().orElse(null);
            if (currentPublished != null) {
                Map<Long, RosterSlot> slotById = new HashMap<>();
                slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(currentPublished.getId())
                        .forEach(s -> slotById.put(s.getId(), s));
                Map<Long, List<Long>> existingPrimary = new HashMap<>();
                Map<Long, List<Long>> existingStandby = new HashMap<>();
                for (Assignment a : assignments.findByRosterVersionIdOrderById(currentPublished.getId())) {
                    if (a.getStatus() != Assignment.Status.PUBLISHED && a.getStatus() != Assignment.Status.CURRENT) continue;
                    RosterSlot slot = slotById.get(a.getRosterSlotId());
                    if (slot == null) continue;
                    if (slot.getSlotType() == RosterSlot.Type.PRIMARY) {
                        existingPrimary.computeIfAbsent(a.getHolidayId(), k -> new ArrayList<>()).add(a.getEmployeeId());
                    } else {
                        existingStandby.computeIfAbsent(a.getHolidayId(), k -> new ArrayList<>()).add(a.getEmployeeId());
                    }
                }
                for (Holiday h : loadAssociatedActiveHolidays(period)) {
                    if (mergedManual.containsKey(h.getId())) continue;
                    List<Long> pList = existingPrimary.getOrDefault(h.getId(), List.of());
                    List<Long> sList = existingStandby.getOrDefault(h.getId(), List.of());
                    if (pList.size() >= h.getPrimaryCount() && sList.size() >= h.getStandbyCount()) {
                        boolean allValid = pList.stream().allMatch(id -> employees.findById(id).map(e -> eligible(e, h.getHolidayDate()) && !isUnavailable(e.getId(), h.getHolidayDate())).orElse(false))
                                && sList.stream().allMatch(id -> employees.findById(id).map(e -> eligible(e, h.getHolidayDate()) && !isUnavailable(e.getId(), h.getHolidayDate())).orElse(false));
                        if (allValid) {
                            List<Long> ordered = new ArrayList<>();
                            ordered.addAll(pList.subList(0, h.getPrimaryCount()));
                            ordered.addAll(sList.subList(0, h.getStandbyCount()));
                            mergedManual.put(h.getId(), ordered);
                        }
                    }
                }
            }
            String key = "AUTO-" + java.util.UUID.randomUUID();
            GenerationResult result = generate(period.getId(), key, null, null, actor,
                    mergedManual, manualTeamIds);
            if (!result.unresolvedGaps().isEmpty()) continue;
            RosterVersion version = publish(result.rosterVersion().getId(),
                    "\"" + result.rosterVersion().getRowVersion() + "\"",
                    "PUB-" + java.util.UUID.randomUUID(), actor);
            published.add(version);
        }
        return published;
    }

    @Transactional(readOnly = true)
    public PeriodDetail getPeriodDetail(long periodId, Authentication actor) {
        requireRosterRead(actor);
        RosterPeriod period = periods.findById(periodId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        List<Holiday> associated = loadAssociatedActiveHolidays(period);
        return new PeriodDetail(period, associated);
    }

    @Transactional
    public List<Holiday> updatePeriodHolidays(long periodId, List<Long> holidayIds, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.GENERATE");
        RosterPeriod period = periods.findByIdForUpdate(periodId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        if (period.getStatus() == RosterPeriod.Status.PUBLISHED || period.getStatus() == RosterPeriod.Status.CLOSED) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Holidays cannot be changed on a published or closed period; create a roster revision instead.");
        }
        List<Holiday> resolved = resolveHolidaysForPeriod(period, holidayIds, true);
        if (jdbc != null) {
            jdbc.update("delete from roster_period_holiday where roster_period_id = ?", periodId);
        }
        savePeriodHolidayAssociations(periodId, resolved, clock.instant());
        appendAudit(actor, "ROSTER_PERIOD_HOLIDAYS_UPDATED", "ROSTER_PERIOD", periodId, null,
                "holidayCount=" + resolved.size());
        return resolved;
    }

    private List<Holiday> resolveHolidaysForPeriod(RosterPeriod period, List<Long> holidayIds, boolean requireHolidays) {
        if (holidayIds != null && !holidayIds.isEmpty()) {
            List<Holiday> found = holidays.findByIdInAndStatusOrderByHolidayDateAsc(
                    holidayIds.stream().distinct().toList(), Holiday.Status.ACTIVE);
            if (found.size() != holidayIds.stream().distinct().count()) {
                throw new OrganizationService.OrganizationValidationException(
                        "One or more selected holidays were not found or are not ACTIVE.");
            }
            for (Holiday h : found) {
                if (h.getHolidayDate().isBefore(period.getStartDate()) || h.getHolidayDate().isAfter(period.getEndDate())) {
                    throw new OrganizationService.OrganizationValidationException(
                            "Holiday '" + h.getName() + "' (" + h.getHolidayDate() + ") is outside the roster period dates.");
                }
            }
            if (jdbc != null && !found.isEmpty()) {
                for (Holiday h : found) {
                    List<Map<String, Object>> linked = jdbc.queryForList("""
                            select rp.id as period_id, rp.period_code
                            from roster_period_holiday rph
                            join roster_period rp on rp.id = rph.roster_period_id
                            where rph.holiday_id = ? and rph.roster_period_id <> ?
                            limit 1
                            """, h.getId(), period.getId());
                    if (!linked.isEmpty()) {
                        String otherCode = String.valueOf(linked.getFirst().get("period_code"));
                        throw new OrganizationService.OrganizationValidationException(
                                "Holiday '" + h.getName() + "' (" + h.getHolidayDate()
                                        + ") is already linked to roster period " + otherCode + ".");
                    }
                }
            }
            return found;
        }
        if (requireHolidays) {
            throw new OrganizationService.OrganizationValidationException(
                    "Select at least one active holiday within the roster period.");
        }
        return holidays.findByStatusAndHolidayDateBetweenOrderByHolidayDateAsc(
                Holiday.Status.ACTIVE, period.getStartDate(), period.getEndDate());
    }

    private void savePeriodHolidayAssociations(long periodId, List<Holiday> toAssociate, Instant now) {
        if (jdbc == null || toAssociate.isEmpty()) return;
        LocalDateTime utcNow = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        for (Holiday h : toAssociate) {
            jdbc.update("""
                    insert ignore into roster_period_holiday (roster_period_id, holiday_id, created_at_utc)
                    values (?, ?, ?)
                    """, periodId, h.getId(), utcNow);
        }
    }

    private List<Holiday> loadAssociatedActiveHolidays(RosterPeriod period) {
        if (jdbc != null) {
            List<Long> ids = jdbc.queryForList("""
                    select rph.holiday_id from roster_period_holiday rph
                    join holiday h on h.id = rph.holiday_id
                    where rph.roster_period_id = ? and h.status = 'ACTIVE'
                    order by h.holiday_date asc
                    """, Long.class, period.getId());
            if (!ids.isEmpty()) {
                return holidays.findByIdInAndStatusOrderByHolidayDateAsc(ids, Holiday.Status.ACTIVE);
            }
        }
        return holidays.findByStatusAndHolidayDateBetweenOrderByHolidayDateAsc(
                Holiday.Status.ACTIVE, period.getStartDate(), period.getEndDate());
    }

    public record PeriodDetail(RosterPeriod period, List<Holiday> holidays) { }

    @Transactional
    public RosterVersion createRevision(long sourceVersionId, String ifMatch, String idempotencyKey,
            String reason, List<RevisionChange> changes, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.REVISE");
        validateIdempotencyKey(idempotencyKey);
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new OrganizationService.OrganizationValidationException(
                    "A revision reason of at most 1000 characters is required.");
        }
        if (changes == null || changes.isEmpty()) {
            throw new OrganizationService.OrganizationValidationException(
                    "At least one revision change is required.");
        }
        String requestFingerprint = sha256(reason + "|" + changes);
        Set<String> changeKeys = new HashSet<>();
        for (RevisionChange change : changes) {
            if (change == null || change.holidayId() == null || change.changeType() == null) {
                throw new OrganizationService.OrganizationValidationException(
                        "Every revision change requires holidayId and changeType.");
            }
            String key = change.holidayId() + ":" + change.changeType() + ":"
                    + (change.changeType() == RevisionChangeType.ASSIGNMENT
                            ? change.slotType() + ":" + change.slotNumber() : "");
            if (!changeKeys.add(key)) {
                throw new OrganizationService.OrganizationValidationException(
                        "A revision cannot contain duplicate changes for the same holiday and slot.");
            }
        }
        RosterVersion source = versions.findByIdForUpdate(sourceVersionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                        "Roster version not found."));
        verifyVersion(ifMatch, source);
        Integer priorRevision = jdbc.queryForObject(
                "select count(*) from roster_revision_request where idempotency_key = ?",
                Integer.class, idempotencyKey);
        if (priorRevision != null && priorRevision > 0) {
            Long existingSource = jdbc.queryForObject(
                    "select source_version_id from roster_revision_request where idempotency_key = ?",
                    Long.class, idempotencyKey);
            if (!Objects.equals(sourceVersionId, existingSource)) {
                throw new OrganizationService.InvalidOrganizationState(
                        "Idempotency key was already used for another roster version.");
            }
            String existingFingerprint = jdbc.queryForObject(
                    "select request_fingerprint from roster_revision_request where idempotency_key = ?",
                    String.class, idempotencyKey);
            if (existingFingerprint != null && !existingFingerprint.equals(requestFingerprint)) {
                throw new OrganizationService.InvalidOrganizationState(
                        "Idempotency key was already used with a different revision request.");
            }
            Long existingChild = jdbc.queryForObject(
                    "select child_version_id from roster_revision_request where idempotency_key = ?",
                    Long.class, idempotencyKey);
            return versions.findById(existingChild)
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                            "Revision version not found."));
        }
        if (source.getStatus() != RosterVersion.Status.PUBLISHED) {
            throw new OrganizationService.OrganizationValidationException(
                    "Only a published roster version can be revised.");
        }
        UserAccount actorAccount = accountFor(actor);
        Instant now = clock.instant();
        RosterVersion child = versions.saveAndFlush(new RosterVersion(
                source.getRosterPeriodId(),
                versions.countByRosterPeriodId(source.getRosterPeriodId()) + 1,
                sourceVersionId, reason, actorAccount.getId(), now));
        jdbc.update("""
                insert into roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot,
                     holiday_name_snapshot, primary_count, standby_count, is_cancelled, snapshot_at_utc)
                select ?, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                       primary_count, standby_count, is_cancelled, ?
                from roster_holiday_requirement_snapshot
                where roster_version_id = ?
                """, child.getId(), LocalDateTime.ofInstant(now, ZoneOffset.UTC), sourceVersionId);
        List<RosterSlot> sourceSlots = slots.findByRosterVersionId(sourceVersionId);
        Map<Long, RosterSlot> clonedSlots = new LinkedHashMap<>();
        List<RosterSlot> childSlots = new ArrayList<>();
        for (RosterSlot sourceSlot : sourceSlots) {
            RosterSlot clone = new RosterSlot(child.getId(), sourceSlot.getHolidayId(),
                    sourceSlot.getSlotType(), sourceSlot.getSlotNumber(), now);
            childSlots.add(clone);
        }
        childSlots = slots.saveAllAndFlush(childSlots);
        for (int i = 0; i < sourceSlots.size(); i++) {
            clonedSlots.put(sourceSlots.get(i).getId(), childSlots.get(i));
        }
        List<Assignment> sourceAssignments = assignments.findByRosterVersionIdOrderById(sourceVersionId);
        List<Assignment> childAssignments = new ArrayList<>();
        for (Assignment sourceAssignment : sourceAssignments) {
            RosterSlot clonedSlot = clonedSlots.get(sourceAssignment.getRosterSlotId());
            if (clonedSlot == null) continue;
            Assignment clone = new Assignment(clonedSlot.getId(), child.getId(),
                    sourceAssignment.getHolidayId(), sourceAssignment.getEmployeeId(),
                    sourceAssignment.getOrigin(), null, null,
                    sourceAssignment.getId(), sourceAssignment.getReason(), now);
            childAssignments.add(clone);
        }
        assignments.saveAll(childAssignments);

        for (RevisionChange change : changes) {
            Holiday sourceHoliday = holidays.findById(change.holidayId())
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                            "Holiday not found."));
            switch (change.changeType()) {
                case ASSIGNMENT -> applyRevisionAssignment(child, clonedSlots, change,
                        actorAccount.getId(), reason, now);
                case DATE -> applyRevisionDate(child, clonedSlots, sourceHoliday, change, now);
                case STAFFING -> applyRevisionStaffing(child, clonedSlots, sourceHoliday, change, now);
                case CANCELLATION -> {
                    if (!Boolean.TRUE.equals(change.cancelled())) {
                        throw new OrganizationService.OrganizationValidationException(
                                "CANCELLATION revision requires cancelled=true.");
                    }
                    cancelRevisionHoliday(child, change, reason, now);
                }
            }
        }
        versions.saveAndFlush(child);
        jdbc.update("""
                insert into roster_revision_request
                    (source_version_id, child_version_id, idempotency_key,
                     requested_by_user_account_id, reason, request_fingerprint, created_at_utc)
                values (?, ?, ?, ?, ?, ?, ?)
                """, sourceVersionId, child.getId(), idempotencyKey, actorAccount.getId(),
                reason, requestFingerprint, LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        appendAudit(actor, "ROSTER_REVISION_CREATED", "ROSTER_VERSION", child.getId(), null,
                "sourceVersionId=" + sourceVersionId + ";reason=" + reason);
        return child;
    }

    private void applyRevisionAssignment(RosterVersion child,
            Map<Long, RosterSlot> clonedSlots, RevisionChange change,
            long actorId, String revisionReason, Instant now) {
        if (change.employeeId() == null || change.slotType() == null
                || change.slotNumber() == null) {
            throw new OrganizationService.OrganizationValidationException(
                    "ASSIGNMENT revision requires employeeId, slotType and slotNumber.");
        }
        Employee employee = employees.findById(change.employeeId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                        "Employee not found."));
        if (isSnapshotCancelled(child.getId(), change.holidayId())) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Assignments cannot be changed for a cancelled holiday.");
        }
        RosterSlot slot = slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(
                        child.getId(), change.holidayId(), change.slotType(),
                        change.slotNumber())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                        "Roster slot not found."));
        Assignment assignment = assignments.findByRosterVersionIdOrderById(child.getId()).stream()
                .filter(row -> row.getRosterSlotId().equals(slot.getId()))
                .findFirst()
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                        "Assignment not found."));
        LocalDate holidayDate = snapshotDate(child.getId(), change.holidayId());
        if (!eligible(employee, holidayDate) || isUnavailable(employee.getId(), holidayDate)) {
            throw new OrganizationService.OrganizationValidationException(
                    "The replacement employee is not eligible and available for this holiday.");
        }
        boolean alreadyAssigned = assignments.findByRosterVersionIdOrderById(child.getId()).stream()
                .filter(row -> !row.getRosterSlotId().equals(slot.getId()))
                .filter(row -> row.getHolidayId().equals(change.holidayId()))
                .filter(row -> row.getStatus() != Assignment.Status.CANCELLED)
                .anyMatch(row -> row.getEmployeeId().equals(employee.getId()));
        if (alreadyAssigned) {
            throw new OrganizationService.OrganizationValidationException(
                    "An employee cannot occupy more than one slot for a holiday.");
        }
        assignment.updateDraftEmployee(employee.getId(), actorId,
                revisionReason, now);
    }

    private void applyRevisionDate(RosterVersion child,
            Map<Long, RosterSlot> clonedSlots, Holiday sourceHoliday,
            RevisionChange change, Instant now) {
        if (change.holidayDate() == null) {
            throw new OrganizationService.OrganizationValidationException(
                    "DATE revision requires holidayDate.");
        }
        if (holidays.existsByHolidayDateAndIdNot(change.holidayDate(), sourceHoliday.getId())) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Another holiday already uses the requested date.");
        }
        jdbc.update("""
                update roster_holiday_requirement_snapshot
                set holiday_date_snapshot = ?
                where roster_version_id = ? and holiday_id = ?
                """, change.holidayDate(), child.getId(), sourceHoliday.getId());
    }

    private void cancelRevisionHoliday(RosterVersion child, RevisionChange change,
            String reason, Instant now) {
        int updated = jdbc.update("""
                update roster_holiday_requirement_snapshot
                set is_cancelled = true
                where roster_version_id = ? and holiday_id = ?
                """, child.getId(), change.holidayId());
        if (updated != 1) {
            throw new OrganizationService.OrganizationNotFound("Roster holiday snapshot not found.");
        }
        for (Assignment assignment : assignments.findByRosterVersionIdOrderById(child.getId())) {
            if (assignment.getHolidayId().equals(change.holidayId())
                    && assignment.getStatus() == Assignment.Status.PROPOSED) {
                assignment.cancelDraft(reason, now);
            }
        }
    }

    private void applyRevisionStaffing(RosterVersion child,
            Map<Long, RosterSlot> clonedSlots, Holiday sourceHoliday,
            RevisionChange change, Instant now) {
        Map<String, Object> snapshot = holidayRequirement(child.getId(), sourceHoliday.getId());
        int primary = change.primaryCount() == null
                ? ((Number) snapshot.get("primary_count")).intValue() : change.primaryCount();
        int standby = change.standbyCount() == null
                ? ((Number) snapshot.get("standby_count")).intValue() : change.standbyCount();
        if (primary < 1 || standby < 0) {
            throw new OrganizationService.OrganizationValidationException(
                    "Primary count must be at least 1 and standby count must not be negative.");
        }
        if (isSnapshotCancelled(child.getId(), sourceHoliday.getId())) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Staffing cannot be changed for a cancelled holiday.");
        }
        jdbc.update("""
                update roster_holiday_requirement_snapshot
                set primary_count = ?, standby_count = ?
                where roster_version_id = ? and holiday_id = ?
                """, primary, standby, child.getId(), sourceHoliday.getId());
        reconcileSlots(child.getId(), sourceHoliday.getId(),
                RosterSlot.Type.PRIMARY, primary, now);
        reconcileSlots(child.getId(), sourceHoliday.getId(),
                RosterSlot.Type.STANDBY, standby, now);
    }

    private void reconcileSlots(long versionId, long holidayId,
            RosterSlot.Type type, int required, Instant now) {
        List<RosterSlot> existing = slots.findByRosterVersionId(versionId).stream()
                .filter(slot -> slot.getHolidayId().equals(holidayId)
                        && slot.getSlotType() == type)
                .sorted(Comparator.comparingInt(RosterSlot::getSlotNumber))
                .toList();
        if (existing.size() > required) {
            for (RosterSlot extra : existing.subList(required, existing.size())) {
                Assignment assignment = assignments.findByRosterVersionIdOrderById(versionId).stream()
                        .filter(row -> row.getRosterSlotId().equals(extra.getId()))
                        .findFirst().orElse(null);
                if (assignment == null) {
                    slots.delete(extra);
                } else {
                    assignment.cancelDraft("Staffing requirement reduced by roster revision.", now);
                }
            }
        } else {
            for (int number = existing.size() + 1; number <= required; number++) {
                slots.save(new RosterSlot(versionId, holidayId, type, number, now));
            }
        }
    }

    /**
     * Generates a new draft {@link RosterVersion} for {@code periodId} by running deterministic
     * branch-and-bound allocation across all active associated holidays, applying any explicit
     * {@code manualAssignments} overrides, and persisting {@link AssignmentExplanation} records.
     *
     * <p>Idempotent per {@code idempotencyKey}. Does not publish automatically; staffing gaps
     * mark the {@link GenerationRun} as {@code PARTIAL} and block publication.
     */
    @Transactional
    public GenerationResult generate(long periodId, String idempotencyKey, String requestedAlgorithm,
                                     String requestedPolicy, Authentication actor) {
        return generate(periodId, idempotencyKey, requestedAlgorithm, requestedPolicy, actor, Map.of());
    }

    /**
     * Generates a new draft {@link RosterVersion} for {@code periodId} by running deterministic
     * branch-and-bound allocation across all active associated holidays, applying any explicit
     * {@code manualAssignments} overrides, and persisting {@link AssignmentExplanation} records.
     *
     * <p>Idempotent per {@code idempotencyKey}. Does not publish automatically; staffing gaps
     * mark the {@link GenerationRun} as {@code PARTIAL} and block publication.
     */
    @Transactional
    public GenerationResult generate(long periodId, String idempotencyKey, String requestedAlgorithm,
                                     String requestedPolicy, Authentication actor,
                                     Map<Long, List<Long>> manualAssignments) {
        return generate(periodId, idempotencyKey, requestedAlgorithm, requestedPolicy,
                actor, manualAssignments, Map.of());
    }

    /**
     * Generates a new draft {@link RosterVersion} for {@code periodId} by running deterministic
     * branch-and-bound allocation across all active associated holidays, applying any explicit
     * {@code manualAssignments} overrides, and persisting {@link AssignmentExplanation} records.
     *
     * <p>Idempotent per {@code idempotencyKey}. Does not publish automatically; staffing gaps
     * mark the {@link GenerationRun} as {@code PARTIAL} and block publication.
     */
    @Transactional
    public GenerationResult generate(long periodId, String idempotencyKey, String requestedAlgorithm,
                                     String requestedPolicy, Authentication actor,
                                     Map<Long, List<Long>> manualAssignments,
                                     Map<Long, Long> manualTeamIds) {
        requireOrganizationPermission(actor, "ROSTER.GENERATE");
        validateIdempotencyKey(idempotencyKey);
        if (requestedPolicy != null && !requestedPolicy.equals(POLICY_VERSION)) {
            throw new OrganizationService.OrganizationValidationException("Only approved policy version 1 is supported.");
        }
        if (requestedAlgorithm != null && !requestedAlgorithm.equals(ALGORITHM_VERSION)) {
            throw new OrganizationService.OrganizationValidationException("Unsupported allocation algorithm version.");
        }
        GenerationRun prior = runs.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (prior != null) {
            RosterVersion priorVersion = versions.findById(prior.getRosterVersionId())
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
            if (!priorVersion.getRosterPeriodId().equals(periodId)) {
                throw new OrganizationService.InvalidOrganizationState("Idempotency key was already used for another resource.");
            }
            return generationResult(prior, priorVersion);
        }

        RosterPeriod period = periods.findByIdForUpdate(periodId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        if (period.getStatus() == RosterPeriod.Status.CLOSED) {
            throw new OrganizationService.InvalidOrganizationState("A closed period cannot be generated without a roster revision.");
        }
        UserAccount actorAccount = accountFor(actor);
        List<Holiday> selectedHolidays = loadAssociatedActiveHolidays(period);
        if (selectedHolidays.isEmpty()) {
            throw new OrganizationService.OrganizationValidationException(
                    "This roster period has no active holidays. Add or select holidays within this period, then try generating again.");
        }

        Instant now = clock.instant();
        RosterVersion version = versions.saveAndFlush(new RosterVersion(periodId,
                versions.countByRosterPeriodId(periodId) + 1, null, null, actorAccount.getId(), now));
        List<RosterSlot> versionSlots = new ArrayList<>();
        Map<Long, Holiday> holidayById = new LinkedHashMap<>();
        for (Holiday holiday : selectedHolidays) {
            holidayById.put(holiday.getId(), holiday);
            jdbc.update("""
                    insert into roster_holiday_requirement_snapshot
                    (roster_version_id, holiday_id, holiday_date_snapshot, holiday_name_snapshot,
                     primary_count, standby_count, is_cancelled, snapshot_at_utc)
                    values (?, ?, ?, ?, ?, ?, false, ?)
                    """, version.getId(), holiday.getId(), holiday.getHolidayDate(), holiday.getName(),
                    holiday.getPrimaryCount(), holiday.getStandbyCount(),
                    LocalDateTime.ofInstant(now, ZoneOffset.UTC));
            for (int i = 1; i <= holiday.getPrimaryCount(); i++) {
                versionSlots.add(new RosterSlot(version.getId(), holiday.getId(), RosterSlot.Type.PRIMARY, i, now));
            }
            for (int i = 1; i <= holiday.getStandbyCount(); i++) {
                versionSlots.add(new RosterSlot(version.getId(), holiday.getId(), RosterSlot.Type.STANDBY, i, now));
            }
        }
        versionSlots = slots.saveAllAndFlush(versionSlots);

        Map<Long, Employee> activeEmployees = new LinkedHashMap<>();
        employees.findByStatus(Employee.Status.ACTIVE).stream()
                .filter(e -> overlapsEmployment(e, period))
                .forEach(e -> activeEmployees.put(e.getId(), e));
        Map<Long, Long> credits = longMap(assignments.effectivePrimaryCredits());
        Map<Long, LocalDate> lastDates = dateMap(assignments.lastEffectivePrimaryDates());
        Map<LocalDate, Map<Long, Long>> teamByEmployeeDate = new HashMap<>();
        Map<LocalDate, List<TeamMembership>> membershipsByDate = new HashMap<>();
        Map<LocalDate, Set<Long>> unavailableByDate = new HashMap<>();
        for (Holiday holiday : selectedHolidays) {
            LocalDate day = holiday.getHolidayDate();
            membershipsByDate.put(day, memberships.findEffectiveOn(day));
            Set<Long> unavailable = new HashSet<>();
            for (AvailabilityRecord record : availability.findEffectiveOn(day)) {
                if (record.getAvailabilityType() == AvailabilityRecord.Type.UNAVAILABLE) {
                    unavailable.add(record.getEmployeeId());
                }
            }
            unavailableByDate.put(day, unavailable);
        }

        List<SlotWork> work = new ArrayList<>(versionSlots.size());
        Set<Long> candidateEmployeeIds = new HashSet<>();
        for (RosterSlot slot : versionSlots) {
            Holiday holiday = holidayById.get(slot.getHolidayId());
            Set<Long> unavailable = unavailableByDate.get(holiday.getHolidayDate());
            Map<Long, Long> teamsForDate = teamByEmployeeDate.computeIfAbsent(holiday.getHolidayDate(), day -> {
                Map<Long, Long> result = new HashMap<>();
                for (TeamMembership membership : membershipsByDate.get(day)) {
                    result.put(membership.getEmployeeId(), membership.getTeamId());
                }
                return result;
            });
            List<Candidate> candidates = activeEmployees.values().stream()
                    .filter(employee -> eligible(employee, holiday.getHolidayDate()))
                    .filter(employee -> !unavailable.contains(employee.getId()))
                    .map(employee -> new Candidate(employee, teamsForDate.get(employee.getId()),
                            credits.getOrDefault(employee.getId(), 0L), lastDates.get(employee.getId())))
                    .sorted(Comparator.comparing(c -> c.employee().getEmployeeCode()))
                    .toList();
            for (Candidate candidate : candidates) candidateEmployeeIds.add(candidate.employee().getId());
            work.add(new SlotWork(slot, holiday, candidates));
        }

        String fingerprint = fingerprint(work, candidateEmployeeIds, credits, lastDates, activeEmployees);
        int runNumber = (int) runs.countByRosterVersionId(version.getId()) + 1;
        GenerationRun run = runs.saveAndFlush(new GenerationRun(version.getId(), runNumber,
                ALGORITHM_VERSION, POLICY_VERSION, fingerprint, idempotencyKey, actorAccount.getId(), now));
        persistGenerationInputs(run, selectedHolidays, activeEmployees, candidateEmployeeIds,
                credits, lastDates, membershipsByDate, work, now);

        Allocator allocator = new Allocator(work, credits, lastDates,
                period.getEndDate(), fingerprint);
        Candidate[] solution = allocator.solve();
        List<Assignment> generated = new ArrayList<>();
        Map<Long, Integer> assignedPrimaryByHoliday = new HashMap<>();
        Map<Long, Integer> assignedStandbyByHoliday = new HashMap<>();
        Map<Long, Set<Long>> manualUsedByHoliday = new HashMap<>();
        for (Map.Entry<Long, List<Long>> entry : manualAssignments.entrySet()) {
            Holiday holiday = holidayById.get(entry.getKey());
            if (holiday != null
                    && entry.getValue() != null
                    && entry.getValue().size() != holiday.getPrimaryCount() + holiday.getStandbyCount()) {
                throw new OrganizationService.OrganizationValidationException(
                        "Manual assignment must select exactly " + (holiday.getPrimaryCount() + holiday.getStandbyCount())
                                + " employees for " + holiday.getName() + ".");
            }
        }
        for (int i = 0; i < work.size(); i++) {
            SlotWork slot = work.get(i);
            Candidate selected = solution[i];
            List<Long> manualIds = manualAssignments == null
                    ? List.of() : manualAssignments.get(slot.holiday().getId());
            if (manualIds != null && !manualIds.isEmpty()) {
                int manualIndex = slot.slot().getSlotType() == RosterSlot.Type.PRIMARY
                        ? slot.slot().getSlotNumber() - 1
                        : slot.holiday().getPrimaryCount() + slot.slot().getSlotNumber() - 1;
                if (manualIndex < manualIds.size()) {
                    Employee manualEmployee = employees.findById(manualIds.get(manualIndex))
                            .orElseThrow(() -> new OrganizationService.OrganizationValidationException(
                                    "A selected manual employee could not be found."));
                    Long selectedTeamId = manualTeamIds.get(slot.holiday().getId());
                    if (selectedTeamId != null) {
                        if (!authorization.isOrganizationScoped(actor)
                                && !authorization.teamScopes(actor).contains(selectedTeamId)) {
                            throw new AccessDeniedException("The selected team is outside your permitted scope.");
                        }
                        boolean inTeam = memberships.findEffectiveOn(slot.holiday().getHolidayDate()).stream()
                                .anyMatch(m -> m.getEmployeeId().equals(manualEmployee.getId())
                                        && m.getTeamId().equals(selectedTeamId));
                        if (!inTeam) {
                            throw new OrganizationService.OrganizationValidationException(
                                    "The manually selected employee is not in the selected team.");
                        }
                    }
                    validateEligibility(manualEmployee, slot.holiday().getHolidayDate());
                    if (isUnavailable(manualEmployee.getId(), slot.holiday().getHolidayDate())) {
                        throw new OrganizationService.OrganizationValidationException(
                                "A manually selected employee is unavailable on " + slot.holiday().getHolidayDate() + ".");
                    }
                    selected = new Candidate(manualEmployee,
                            memberships.findEffectiveOn(slot.holiday().getHolidayDate()).stream()
                                    .filter(m -> m.getEmployeeId().equals(manualEmployee.getId()))
                                    .map(TeamMembership::getTeamId).findFirst().orElse(null),
                            credits.getOrDefault(manualEmployee.getId(), 0L),
                            lastDates.get(manualEmployee.getId()));
                    if (!manualUsedByHoliday.computeIfAbsent(slot.holiday().getId(), ignored -> new HashSet<>())
                            .add(manualEmployee.getId())) {
                        throw new OrganizationService.OrganizationValidationException(
                                "The same employee cannot occupy more than one slot for " + slot.holiday().getName() + ".");
                    }
                }
            }
            if (selected == null) continue;
            generated.add(new Assignment(slot.slot().getId(), version.getId(), slot.holiday().getId(),
                    selected.employee().getId(),
                    manualIds != null && !manualIds.isEmpty() ? Assignment.Origin.MANUAL : Assignment.Origin.AUTO,
                    manualIds != null && !manualIds.isEmpty() ? actorAccount.getId() : null,
                    run.getId(), null,
                    manualIds != null && !manualIds.isEmpty() ? "Direct holiday assignment" : null, now));
            if (slot.slot().getSlotType() == RosterSlot.Type.PRIMARY) {
                assignedPrimaryByHoliday.merge(slot.holiday().getId(), 1, Integer::sum);
            } else {
                assignedStandbyByHoliday.merge(slot.holiday().getId(), 1, Integer::sum);
            }
        }
        assignments.saveAll(generated);
        persistAssignmentExplanations(generated, work, solution, manualAssignments,
                credits, lastDates, now);

        List<StaffingGap> gaps = new ArrayList<>();
        for (Holiday holiday : selectedHolidays) {
            int primary = assignedPrimaryByHoliday.getOrDefault(holiday.getId(), 0);
            int standby = assignedStandbyByHoliday.getOrDefault(holiday.getId(), 0);
            if (primary < holiday.getPrimaryCount()) {
                gaps.add(new StaffingGap(holiday.getId(), holiday.getPrimaryCount(), primary,
                        "Insufficient eligible and available employees for all Primary slots."));
            }
            if (standby < holiday.getStandbyCount()) {
                gaps.add(new StaffingGap(holiday.getId(), holiday.getPrimaryCount(), primary,
                        "Insufficient eligible and available employees for all Standby slots."));
            }
        }
        boolean complete = gaps.isEmpty();
        String summary = complete
                ? "All configured Primary and Standby slots are assigned."
                : "Draft generated with " + gaps.size() + " staffing gap(s); publication is blocked.";
        List<String> explanations = allocator.explanations(solution);
        run.complete(complete ? GenerationRun.Status.SUCCEEDED : GenerationRun.Status.PARTIAL,
                summary, String.join("\n", explanations), clock.instant());
        appendAudit(actor, "ROSTER_DRAFT_GENERATED", "ROSTER_VERSION", version.getId(),
                null, "generationRunId=" + run.getId() + "; fingerprint=" + fingerprint);
        return new GenerationResult(run.getId(), version, summary, gaps, explanations);
    }

    @Transactional(readOnly = true)
    public RosterView getRoster(long periodId, String requestedStatus, Long requestedVersionId,
                                Authentication actor) {
        requireRosterRead(actor);
        RosterPeriod period = periods.findById(periodId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        List<RosterVersion> allVersions = versions.findByRosterPeriodIdOrderByVersionNumberDesc(periodId);
        if (requestedStatus != null && !Set.of("DRAFT", "REVIEWED", "PUBLISHED").contains(requestedStatus)) {
            throw new OrganizationService.OrganizationValidationException("status must be DRAFT, REVIEWED, or PUBLISHED.");
        }
        RosterVersion selected;
        if (requestedVersionId != null) {
            selected = allVersions.stream().filter(v -> v.getId().equals(requestedVersionId))
                    .findFirst().orElseThrow(() ->
                            new OrganizationService.OrganizationNotFound("Roster version not found in this period."));
            if (requestedStatus != null && !selected.getStatus().name().equals(requestedStatus)) {
                throw new OrganizationService.OrganizationValidationException(
                        "status must match the selected roster version.");
            }
        } else {
            RosterVersion.Status selectedStatus = requestedStatus == null ? RosterVersion.Status.PUBLISHED
                    : RosterVersion.Status.valueOf(requestedStatus);
            selected = allVersions.stream().filter(v -> v.getStatus() == selectedStatus).findFirst().orElse(null);
        }
        if (selected == null) return new RosterView(PeriodView.from(period), allVersions.stream().map(VersionView::from).toList(), List.of(), List.of());
        List<RosterSlot> rosterSlots = slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(selected.getId());
        List<Assignment> rosterAssignments = assignments.findByRosterVersionIdOrderById(selected.getId());
        Map<Long, HolidaySnapshot> holidaySnapshots = holidaySnapshots(selected.getId());
        if (!authorization.isOrganizationScoped(actor)) {
            rosterAssignments = rosterAssignments.stream()
                    .filter(a -> {
                        HolidaySnapshot snapshot = holidaySnapshots.get(a.getHolidayId());
                        return snapshot != null && canReadAssignment(actor, a.getEmployeeId(), snapshot.date());
                    })
                    .toList();
            Set<Long> visibleAssignmentIds = rosterAssignments.stream().map(Assignment::getRosterSlotId)
                    .collect(java.util.stream.Collectors.toSet());
            rosterSlots = rosterSlots.stream()
                    .filter(slot -> visibleAssignmentIds.contains(slot.getId()))
                    .toList();
        }
        List<RosterSlot> visibleSlots = rosterSlots;
        List<Assignment> visibleAssignments = rosterAssignments;
        Map<Long, Assignment> assignmentBySlot = new HashMap<>();
        visibleAssignments.forEach(a -> assignmentBySlot.put(a.getRosterSlotId(), a));
        Map<Long, Employee> employeeMap = new HashMap<>();
        for (Assignment assignment : visibleAssignments) {
            employees.findById(assignment.getEmployeeId()).ifPresent(e -> employeeMap.put(e.getId(), e));
        }
        List<SlotView> slotViews = visibleSlots.stream().map(slot -> {
            HolidaySnapshot holiday = holidaySnapshots.get(slot.getHolidayId());
            Assignment assignment = assignmentBySlot.get(slot.getId());
            return new SlotView(slot.getId(), slot.getHolidayId(), holiday == null ? "" : holiday.name(),
                    holiday == null ? null : holiday.date(), slot.getSlotType().name(), slot.getSlotNumber(),
                    assignment == null ? null : assignment.getId());
        }).toList();
        List<AssignmentView> assignmentViews = visibleAssignments.stream().map(assignment -> {
            RosterSlot slot = visibleSlots.stream().filter(s -> s.getId().equals(assignment.getRosterSlotId())).findFirst().orElseThrow();
            HolidaySnapshot holiday = holidaySnapshots.get(assignment.getHolidayId());
            Employee employee = employeeMap.get(assignment.getEmployeeId());
            return new AssignmentView(assignment.getId(), assignment.getRosterVersionId(), assignment.getHolidayId(),
                    holiday == null ? "" : holiday.name(), holiday == null ? null : holiday.date(),
                    slot.getSlotType().name(), slot.getSlotNumber(), assignment.getEmployeeId(),
                    employee == null ? "" : employee.getDisplayName(), assignment.getOrigin().name(),
                    assignment.getStatus().name(), assignment.getReason());
        }).toList();
        return new RosterView(PeriodView.from(period), allVersions.stream().map(VersionView::from).toList(), slotViews, assignmentViews);
    }

    @Transactional(readOnly = true)
    public Page<GenerationRun> listGenerationRuns(long periodId, int page, int pageSize, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.READ");
        if (!periods.existsById(periodId)) throw new OrganizationService.OrganizationNotFound("Roster period not found.");
        List<Long> versionIds = versions.findByRosterPeriodIdOrderByVersionNumberDesc(periodId).stream()
                .map(RosterVersion::getId).toList();
        if (versionIds.isEmpty()) return Page.empty(PageRequest.of(page, pageSize));
        return runs.findByRosterVersionIdIn(versionIds, PageRequest.of(page, pageSize));
    }

    @Transactional(readOnly = true)
    public Page<EmployeeCandidate> listDraftCandidates(long versionId, long holidayId, RosterSlot.Type slotType,
                                                        int slotNumber, int page, int pageSize,
                                                        Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.MANUAL_ASSIGN");
        RosterVersion version = versions.findById(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        ensureDraft(version);
        RosterSlot slot = slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(
                        versionId, holidayId, slotType, slotNumber)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster slot not found."));
        LocalDate holidayDate = snapshotDate(versionId, holidayId);
        Set<Long> occupied = assignments.findByRosterVersionIdOrderById(versionId).stream()
                .filter(a -> a.getHolidayId().equals(holidayId) && !a.getRosterSlotId().equals(slot.getId()))
                .map(Assignment::getEmployeeId).collect(java.util.stream.Collectors.toSet());
        List<EmployeeCandidate> candidates = employees.findByStatus(Employee.Status.ACTIVE).stream()
                .filter(e -> eligible(e, holidayDate))
                .filter(e -> !occupied.contains(e.getId()))
                .filter(e -> !isUnavailable(e.getId(), holidayDate))
                .sorted(Comparator.comparing(Employee::getEmployeeCode))
                .map(e -> new EmployeeCandidate(e.getId(), e.getDisplayName()))
                .toList();
        int from = Math.min(page * pageSize, candidates.size());
        int to = Math.min(from + pageSize, candidates.size());
        return new PageImpl<>(candidates.subList(from, to), PageRequest.of(page, pageSize), candidates.size());
    }

    @Transactional
    public Assignment addDraftAssignment(long versionId, long holidayId, RosterSlot.Type slotType,
                                         int slotNumber, long employeeId, String reason, String ifMatch,
                                         Authentication actor) {
        return addDraftAssignment(versionId, holidayId, slotType, slotNumber, employeeId,
                reason, ifMatch, null, actor);
    }

    public Assignment addStandbyVacancyAssignment(long vacancyId, long versionId, long holidayId,
            int slotNumber, long employeeId, String reason, String ifMatch, Authentication actor) {
        return addDraftAssignment(versionId, holidayId, RosterSlot.Type.STANDBY, slotNumber,
                employeeId, reason, ifMatch, vacancyId, actor);
    }

    private Assignment addDraftAssignment(long versionId, long holidayId, RosterSlot.Type slotType,
            int slotNumber, long employeeId, String reason, String ifMatch, Long resolvingVacancyId,
            Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.MANUAL_ASSIGN");
        RosterVersion version = versions.findByIdForUpdate(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        verifyVersion(ifMatch, version);
        ensureDraft(version);
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new OrganizationService.OrganizationValidationException("A manual assignment reason of at most 1000 characters is required.");
        }
        RosterSlot slot = slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(
                        versionId, holidayId, slotType, slotNumber)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster slot not found."));
        Long openVacancyId = jdbc.query("""
                select id from standby_vacancy
                where roster_version_id = ? and roster_slot_id = ? and vacancy_status = 'OPEN'
                for update
                """, rs -> rs.next() ? rs.getLong(1) : null, versionId, slot.getId());
        if (openVacancyId != null && !openVacancyId.equals(resolvingVacancyId)) {
            throw new OrganizationService.InvalidOrganizationState(
                    "This Standby slot is an open manager-resolution task; use the explicit vacancy-resolution operation.");
        }
        if (resolvingVacancyId != null && !resolvingVacancyId.equals(openVacancyId)) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The Standby vacancy is no longer open for this roster slot.");
        }
        if (assignments.existsByRosterSlotId(slot.getId())) {
            throw new OrganizationService.InvalidOrganizationState("The requested roster slot is already assigned.");
        }
        LocalDate holidayDate = snapshotDate(versionId, holidayId);
        Employee employee = employees.findById(employeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        validateEligibility(employee, holidayDate);
        if (isUnavailable(employeeId, holidayDate)
                || assignments.existsByRosterVersionIdAndHolidayIdAndEmployeeId(versionId, holidayId, employeeId)) {
            throw new OrganizationService.OrganizationValidationException("Employee is unavailable or already assigned to this holiday.");
        }
        UserAccount account = accountFor(actor);
        Instant now = clock.instant();
        Assignment assignment = assignments.save(new Assignment(slot.getId(), versionId, holidayId, employeeId,
                Assignment.Origin.MANUAL, account.getId(), null, reason.trim(), now));
        version.touch(now);
        versions.saveAndFlush(version);
        appendAudit(actor, "ROSTER_ASSIGNMENT_CREATED", "ASSIGNMENT", assignment.getId(),
                null, "employeeId=" + employeeId + "; reason=" + reason.trim());
        return assignment;
    }

    @Transactional
    public Assignment updateDraftAssignment(long versionId, long assignmentId, long employeeId, String reason,
                                            String ifMatch, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.MANUAL_ASSIGN");
        RosterVersion version = versions.findByIdForUpdate(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        verifyVersion(ifMatch, version);
        ensureDraft(version);
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment not found."));
        if (!assignment.getRosterVersionId().equals(versionId)) {
            throw new OrganizationService.OrganizationNotFound("Assignment not found in this roster version.");
        }
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new OrganizationService.OrganizationValidationException("A manual assignment reason of at most 1000 characters is required.");
        }
        LocalDate holidayDate = snapshotDate(versionId, assignment.getHolidayId());
        Employee employee = employees.findById(employeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        validateEligibility(employee, holidayDate);
        boolean duplicate = assignments.existsByRosterVersionIdAndHolidayIdAndEmployeeId(
                versionId, assignment.getHolidayId(), employeeId);
        if (isUnavailable(employeeId, holidayDate)
                || (duplicate && !assignment.getEmployeeId().equals(employeeId))) {
            throw new OrganizationService.OrganizationValidationException("Employee is unavailable or already assigned to this holiday.");
        }
        Long oldEmployeeId = assignment.getEmployeeId();
        assignment.updateDraftEmployee(employeeId, accountFor(actor).getId(), reason.trim(), clock.instant());
        assignments.save(assignment);
        version.touch(clock.instant());
        versions.saveAndFlush(version);
        appendAudit(actor, "ROSTER_ASSIGNMENT_UPDATED", "ASSIGNMENT", assignment.getId(),
                "employeeId=" + oldEmployeeId, "employeeId=" + employeeId + "; reason=" + reason.trim());
        return assignment;
    }

    @Transactional
    public RosterVersion directReplaceAssignment(long publishedAssignmentId, long replacementEmployeeId,
                                                  String reason, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.MANUAL_ASSIGN");
        if (reason == null || reason.isBlank() || reason.length() > 1000) {
            throw new OrganizationService.OrganizationValidationException(
                    "A direct replacement reason of at most 1000 characters is required.");
        }
        Assignment original = assignments.findByIdForUpdate(publishedAssignmentId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Published assignment not found."));
        RosterVersion source = versions.findById(original.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        if (source.getStatus() != RosterVersion.Status.PUBLISHED
                || original.getStatus() != Assignment.Status.PUBLISHED) {
            throw new OrganizationService.InvalidOrganizationState(
                    "Direct replacement requires an assignment in the current published roster.");
        }
        RosterPeriod period = periods.findById(source.getRosterPeriodId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        LocalDate holidayDate = snapshotDate(source.getId(), original.getHolidayId());
        Employee replacement = employees.findById(replacementEmployeeId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement employee not found."));
        validateEligibility(replacement, holidayDate);
        if (isUnavailable(replacementEmployeeId, holidayDate)) {
            throw new OrganizationService.OrganizationValidationException(
                    "The replacement employee is unavailable on this holiday.");
        }

        RosterSlot originalSlot = slots.findById(original.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment slot not found."));
        GenerationResult generated = generate(period.getId(),
                "DIRECT-" + java.util.UUID.randomUUID(), null, null, actor);
        if (!generated.unresolvedGaps().isEmpty()) {
            throw new OrganizationService.InvalidOrganizationState(
                    "The replacement could not be published because roster generation left staffing gaps.");
        }
        RosterSlot draftSlot = slots.findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(
                        generated.rosterVersion().getId(), original.getHolidayId(),
                        originalSlot.getSlotType(), originalSlot.getSlotNumber())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement roster slot not found."));
        Assignment draftAssignment = assignments
                .findByRosterVersionIdAndRosterSlotId(generated.rosterVersion().getId(), draftSlot.getId())
                .stream().findFirst()
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Replacement assignment not found."));
        updateDraftAssignment(generated.rosterVersion().getId(), draftAssignment.getId(),
                replacementEmployeeId, reason, "\"" + generated.rosterVersion().getRowVersion() + "\"", actor);
        RosterVersion changedDraft = versions.findById(generated.rosterVersion().getId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Draft roster version not found."));
        RosterVersion published = publish(generated.rosterVersion().getId(),
                "\"" + changedDraft.getRowVersion() + "\"",
                "REPLACE-" + java.util.UUID.randomUUID(), actor);
        appendAudit(actor, "DIRECT_REPLACEMENT_COMPLETED", "ASSIGNMENT", published.getId(),
                "employeeId=" + original.getEmployeeId(),
                "employeeId=" + replacementEmployeeId + "; reason=" + reason.trim());
        return published;
    }

    @Transactional(readOnly = true)
    public AssignmentView assignmentView(Assignment assignment) {
        RosterSlot slot = slots.findById(assignment.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster slot not found."));
        HolidaySnapshot holiday = holidaySnapshots(assignment.getRosterVersionId())
                .get(assignment.getHolidayId());
        if (holiday == null) throw new OrganizationService.OrganizationNotFound("Roster holiday snapshot not found.");
        Employee employee = employees.findById(assignment.getEmployeeId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        return new AssignmentView(assignment.getId(), assignment.getRosterVersionId(), assignment.getHolidayId(),
                holiday.name(), holiday.date(), slot.getSlotType().name(), slot.getSlotNumber(),
                assignment.getEmployeeId(), employee.getDisplayName(), assignment.getOrigin().name(),
                assignment.getStatus().name(), assignment.getReason());
    }

    @Transactional(readOnly = true)
    public long versionRowVersion(long versionId) {
        return versions.findById(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."))
                .getRowVersion();
    }

    /**
     * Atomically publishes a feasible {@link RosterVersion}, superseding any previously published
     * version in the same period, recording holiday requirement snapshots, updating assignment
     * statuses to {@code PUBLISHED}, writing an audit event, and queuing {@code ROSTER_PUBLISHED}
     * notifications in {@code notification_outbox}.
     */
    @Transactional
    public RosterVersion publish(long versionId, String ifMatch, String idempotencyKey, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.PUBLISH");
        validateIdempotencyKey(idempotencyKey);
        Long priorResult = idempotentResult("PUBLISH", versionId, idempotencyKey);
        if (priorResult != null) return versions.findById(priorResult)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Published roster version not found."));
        RosterVersion version = versions.findByIdForUpdate(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        verifyVersion(ifMatch, version);
        if (version.getStatus() != RosterVersion.Status.DRAFT && version.getStatus() != RosterVersion.Status.REVIEWED) {
            throw new OrganizationService.InvalidOrganizationState("Only a draft roster version can be published.");
        }
        UserAccount publisher = accountFor(actor);
        if (version.getParentVersionId() != null && Objects.equals(version.getCreatedByUserAccountId(), publisher.getId())) {
            throw new AccessDeniedException("A roster revision must be published by a different authorized actor.");
        }
        List<RosterSlot> rosterSlots = slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(versionId);
        List<Assignment> rosterAssignments = assignments.findByRosterVersionIdOrderById(versionId);
        Map<Long, HolidaySnapshot> snapshots = holidaySnapshots(versionId);
        Map<Long, Assignment> assignmentBySlot = new HashMap<>();
        rosterAssignments.forEach(a -> assignmentBySlot.put(a.getRosterSlotId(), a));
        Map<Long, Set<Long>> usedByHoliday = new HashMap<>();
        for (RosterSlot slot : rosterSlots) {
            HolidaySnapshot holiday = snapshots.get(slot.getHolidayId());
            if (holiday == null) {
                throw new OrganizationService.OrganizationValidationException(
                        "Roster holiday snapshot is missing.");
            }
            if (holiday.cancelled()) continue;
            Assignment assignment = assignmentBySlot.get(slot.getId());
            if (assignment != null && assignment.getStatus() == Assignment.Status.CANCELLED) continue;
            if (assignment == null) {
                throw new OrganizationService.OrganizationValidationException("Every configured roster slot must be assigned before publication.");
            }
            if (!usedByHoliday.computeIfAbsent(slot.getHolidayId(), ignored -> new HashSet<>()).add(assignment.getEmployeeId())) {
                throw new OrganizationService.OrganizationValidationException("An employee cannot occupy more than one slot for a holiday.");
            }
            Employee employee = employees.findById(assignment.getEmployeeId())
                    .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assigned employee not found."));
            validateEligibility(employee, holiday.date());
            if (isUnavailable(assignment.getEmployeeId(), holiday.date())) {
                throw new OrganizationService.OrganizationValidationException("A current availability declaration conflicts with this assignment.");
            }
            validateHolidaySnapshot(versionId, slot.getHolidayId());
        }
        Integer unresolvedVacancies = jdbc.queryForObject(
                "select count(*) from standby_vacancy where roster_version_id = ? and vacancy_status = 'OPEN'",
                Integer.class, versionId);
        if (unresolvedVacancies != null && unresolvedVacancies > 0) {
            throw new OrganizationService.OrganizationValidationException(
                    "Every Standby promotion vacancy must be explicitly resolved by an authorized manager before publication.");
        }
        Instant now = clock.instant();
        RosterPeriod period = periods.findByIdForUpdate(version.getRosterPeriodId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        for (RosterVersion previous : versions.findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(
                period.getId(), RosterVersion.Status.PUBLISHED)) {
            previous.supersede(now);
        }
        rosterAssignments.stream().filter(a -> a.getStatus() == Assignment.Status.PROPOSED)
                .forEach(a -> a.publish(now));
        version.publish(publisher.getId(), now);
        period.markPublished(now);
        assignments.saveAll(rosterAssignments);
        versions.saveAndFlush(version);
        periods.saveAndFlush(period);
        jdbc.update("""
                insert into roster_operation_idempotency
                (idempotency_key, operation_type, resource_id, result_resource_id, created_at_utc)
                values (?, 'PUBLISH', ?, ?, ?)
                """, idempotencyKey, versionId, versionId, LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        appendAudit(actor, "ROSTER_VERSION_PUBLISHED", "ROSTER_VERSION", versionId, null,
                "rosterPeriodId=" + period.getId());
        notifyPublishedAssignments(version, rosterAssignments, now);
        return version;
    }

    private void persistGenerationInputs(GenerationRun run, List<Holiday> selectedHolidays,
                                         Map<Long, Employee> activeEmployees, Set<Long> candidateEmployeeIds,
                                         Map<Long, Long> credits, Map<Long, LocalDate> lastDates,
                                         Map<LocalDate, List<TeamMembership>> membershipsByDate,
                                         List<SlotWork> work, Instant now) {
        String timezone = businessDates.zone().getId();
        int order = 0;
        for (Holiday holiday : selectedHolidays) {
            jdbc.update("""
                    insert into generation_holiday_input
                    (generation_run_id, holiday_id, holiday_date_snapshot, primary_count_snapshot,
                     standby_count_snapshot, holiday_timezone_snapshot, input_order, created_at_utc)
                    values (?, ?, ?, ?, ?, ?, ?, ?)
                    """, run.getId(), holiday.getId(), Date.valueOf(holiday.getHolidayDate()),
                    holiday.getPrimaryCount(), holiday.getStandbyCount(), timezone, ++order,
                    LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        }
        Map<LocalDate, Map<Long, Long>> teamSnapshot = new HashMap<>();
        for (Map.Entry<LocalDate, List<TeamMembership>> entry : membershipsByDate.entrySet()) {
            Map<Long, Long> dated = new HashMap<>();
            entry.getValue().forEach(m -> dated.put(m.getEmployeeId(), m.getTeamId()));
            teamSnapshot.put(entry.getKey(), dated);
        }
        for (Employee employee : activeEmployees.values()) {
            LocalDate day = selectedHolidays.getFirst().getHolidayDate();
            Long teamId = teamSnapshot.getOrDefault(day, Map.of()).get(employee.getId());
            jdbc.update("""
                    insert into generation_candidate_input
                    (generation_run_id, employee_id, eligible_flag, eligibility_reason,
                     published_primary_count_snapshot, last_published_primary_date, team_id_snapshot, created_at_utc)
                    values (?, ?, ?, ?, ?, ?, ?, ?)
                    """, run.getId(), employee.getId(), candidateEmployeeIds.contains(employee.getId()),
                    candidateEmployeeIds.contains(employee.getId()) ? null : "Not eligible for any selected slot.",
                    credits.getOrDefault(employee.getId(), 0L),
                    lastDates.get(employee.getId()) == null ? null : Date.valueOf(lastDates.get(employee.getId())),
                    teamId, LocalDateTime.ofInstant(now, ZoneOffset.UTC));
        }
    }

    private void validateHolidaySnapshot(long versionId, long holidayId) {
        List<Map<String, Object>> snapshots = jdbc.queryForList("""
                select primary_count, standby_count, holiday_date_snapshot, is_cancelled
                from roster_holiday_requirement_snapshot
                where roster_version_id = ? and holiday_id = ?
                """, versionId, holidayId);
        if (snapshots.isEmpty()) throw new OrganizationService.OrganizationValidationException("Roster staffing snapshot is missing.");
        Map<String, Object> snapshot = snapshots.getFirst();
        if (Boolean.TRUE.equals(snapshot.get("is_cancelled"))) return;
        RosterVersion version = versions.findById(versionId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        Holiday holiday = holidays.findById(holidayId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster holiday not found."));
        if (version.getParentVersionId() == null
                && (!((Date) snapshot.get("holiday_date_snapshot")).toLocalDate().equals(holiday.getHolidayDate())
                || ((Number) snapshot.get("primary_count")).intValue() != holiday.getPrimaryCount()
                || ((Number) snapshot.get("standby_count")).intValue() != holiday.getStandbyCount())) {
            throw new OrganizationService.OrganizationValidationException(
                    "Holiday details changed after generation; create a roster revision.");
        }
        List<Map<String, Object>> generatedSnapshot = version.getParentVersionId() == null
                ? jdbc.queryForList("""
                    select holiday_date_snapshot, primary_count_snapshot, standby_count_snapshot
                    from generation_holiday_input gi
                    join generation_run gr on gr.id = gi.generation_run_id
                    where gr.roster_version_id = ? and gi.holiday_id = ?
                    order by gr.id desc limit 1
                    """, versionId, holidayId)
                : List.of();
        if (!generatedSnapshot.isEmpty()) {
            Map<String, Object> input = generatedSnapshot.getFirst();
            LocalDate date = ((Date) input.get("holiday_date_snapshot")).toLocalDate();
            if (!date.equals(((Date) snapshot.get("holiday_date_snapshot")).toLocalDate())
                    || ((Number) input.get("primary_count_snapshot")).intValue()
                            != ((Number) snapshot.get("primary_count")).intValue()
                    || ((Number) input.get("standby_count_snapshot")).intValue()
                            != ((Number) snapshot.get("standby_count")).intValue()) {
                throw new OrganizationService.OrganizationValidationException("Holiday details changed after generation; regenerate or revise the roster.");
            }
        }
    }

    private boolean isUnavailable(Long employeeId, LocalDate date) {
        return availability.findEffectiveOn(date).stream()
                .anyMatch(record -> record.getEmployeeId().equals(employeeId)
                        && record.getAvailabilityType() == AvailabilityRecord.Type.UNAVAILABLE);
    }

    private LocalDate snapshotDate(long versionId, long holidayId) {
        HolidaySnapshot snapshot = holidaySnapshots(versionId).get(holidayId);
        if (snapshot == null) throw new OrganizationService.OrganizationNotFound(
                "Roster holiday snapshot not found.");
        return snapshot.date();
    }

    private boolean isSnapshotCancelled(long versionId, long holidayId) {
        HolidaySnapshot snapshot = holidaySnapshots(versionId).get(holidayId);
        return snapshot != null && snapshot.cancelled();
    }

    private Map<String, Object> holidayRequirement(long versionId, long holidayId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                select primary_count, standby_count
                from roster_holiday_requirement_snapshot
                where roster_version_id = ? and holiday_id = ?
                """, versionId, holidayId);
        if (rows.isEmpty()) throw new OrganizationService.OrganizationNotFound(
                "Roster holiday snapshot not found.");
        return rows.getFirst();
    }

    private Map<Long, HolidaySnapshot> holidaySnapshots(long versionId) {
        Map<Long, HolidaySnapshot> result = new HashMap<>();
        jdbc.queryForList("""
                select holiday_id, holiday_name_snapshot, holiday_date_snapshot, is_cancelled
                from roster_holiday_requirement_snapshot
                where roster_version_id = ?
                """, versionId).forEach(row -> {
            long holidayId = ((Number) row.get("holiday_id")).longValue();
            result.put(holidayId, new HolidaySnapshot(
                    (String) row.get("holiday_name_snapshot"),
                    ((Date) row.get("holiday_date_snapshot")).toLocalDate(),
                    Boolean.TRUE.equals(row.get("is_cancelled"))));
        });
        return result;
    }

    private record HolidaySnapshot(String name, LocalDate date, boolean cancelled) { }

    private static boolean overlapsEmployment(Employee employee, RosterPeriod period) {
        return employee.getEmploymentStartDate() == null
                || !employee.getEmploymentStartDate().isAfter(period.getEndDate())
                && (employee.getEmploymentEndDate() == null || !employee.getEmploymentEndDate().isBefore(period.getStartDate()));
    }

    private boolean eligible(Employee employee, LocalDate date) {
        try {
            validateEligibility(employee, date);
            return true;
        } catch (OrganizationService.OrganizationValidationException ex) {
            return false;
        }
    }

    /**
     * Validates hard employee eligibility on a given holiday date:
     * active status, employment interval coverage, rotation eligibility window,
     * and exclusion of ADMIN and MANAGER roles from Primary/Standby duty.
     */
    private void validateEligibility(Employee employee, LocalDate date) {
        if (employee.getStatus() != Employee.Status.ACTIVE
                || (employee.getEmploymentStartDate() != null && employee.getEmploymentStartDate().isAfter(date))
                || (employee.getEmploymentEndDate() != null && employee.getEmploymentEndDate().isBefore(date))
                || !employee.isRotationEligibleOn(date)) {
            throw new OrganizationService.OrganizationValidationException("Assigned employee is not active and rotation-eligible on the holiday date.");
        }
        if (isAdminEmployee(employee.getId(), date)) {
            throw new OrganizationService.OrganizationValidationException("Administrators are excluded from Primary and Standby duty assignments.");
        }
        if (isManagerEmployee(employee.getId(), date)) {
            throw new OrganizationService.OrganizationValidationException("Managers are excluded from Primary and Standby duty assignments.");
        }
    }

    private boolean isManagerEmployee(long employeeId, LocalDate date) {
        if (jdbc == null) {
            return false;
        }
        Integer count = jdbc.queryForObject("""
                select count(*) from user_account ua
                join user_role_assignment ura on ura.user_account_id = ua.id
                join app_role r on r.id = ura.role_id
                where ua.employee_id = ?
                  and r.role_code = 'MANAGER'
                  and ura.valid_from <= ?
                  and (ura.valid_to is null or ura.valid_to >= ?)
                """, Integer.class, employeeId, Date.valueOf(date), Date.valueOf(date));
        return count != null && count > 0;
    }

    private String generateUniquePeriodCode(LocalDate startDate) {
        LocalDate base = startDate != null ? startDate : businessDates.today();
        String prefix = String.format(java.util.Locale.ROOT, "RP-%04d%02d-", base.getYear(), base.getMonthValue());
        int seq = 1;
        String candidate;
        do {
            candidate = prefix + String.format(java.util.Locale.ROOT, "%03d", seq++);
        } while (periods.existsByPeriodCodeIgnoreCase(candidate));
        return candidate;
    }

    private String generateUniquePeriodCodeWithSuffix(LocalDate startDate) {
        LocalDate base = startDate != null ? startDate : businessDates.today();
        String prefix = String.format(java.util.Locale.ROOT, "RP-%04d%02d-", base.getYear(), base.getMonthValue());
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 6).toUpperCase(java.util.Locale.ROOT);
        return prefix + suffix;
    }

    /**
     * Ensures recurring weekend holidays (every Sunday, 2nd Saturday, and 4th Saturday)
     * within {@code period} exist as ACTIVE {@link Holiday} rows without duplicating
     * already-configured dates. 1st, 3rd, and 5th Saturdays remain working days unless
     * separately configured.
     */
    private void syncRecurringHolidaysForPeriod(RosterPeriod period, Instant now) {
        if (period == null || period.getStartDate() == null || period.getEndDate() == null) return;
        for (LocalDate d = period.getStartDate(); !d.isAfter(period.getEndDate()); d = d.plusDays(1)) {
            if (!RecurringHolidayPolicy.isRecurringHoliday(d)) continue;
            if (holidays.findByHolidayDate(d).isPresent()) continue;
            String classification = RecurringHolidayPolicy.classification(d);
            holidays.saveAndFlush(new Holiday(
                    RecurringHolidayPolicy.displayName(d),
                    "Synchronized from recurring weekend policy (" + classification + ").",
                    classification,
                    d,
                    1,
                    1,
                    null,
                    null,
                    Holiday.Status.ACTIVE,
                    now));
        }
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
                  and r.role_code = 'ADMIN'
                  and ura.valid_from <= ?
                  and (ura.valid_to is null or ura.valid_to >= ?)
                """, Integer.class, employeeId, Date.valueOf(date), Date.valueOf(date));
        return count != null && count > 0;
    }

    private UserAccount accountFor(Authentication actor) {
        return accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Authenticated account not found."));
    }

    private void requireOrganizationPermission(Authentication actor, String permission) {
        if (!authorization.hasPermission(actor, permission) || !authorization.isOrganizationScoped(actor)) {
            throw new AccessDeniedException("The required organization-scoped permission is not granted.");
        }
    }

    private void requireRosterRead(Authentication actor) {
        boolean adminOrManager = actor != null && actor.getAuthorities().stream()
                .map(granted -> granted.getAuthority())
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority)
                        || "ROLE_MANAGER".equals(authority));
        if (!adminOrManager) {
            throw new AccessDeniedException("Roster records are restricted to Administrators and Managers.");
        }
        if (!authorization.hasPermission(actor, "ROSTER.READ")
                || (!authorization.isOrganizationScoped(actor) && authorization.ownEmployeeId(actor) == null
                && authorization.teamScopes(actor).isEmpty())) {
            throw new AccessDeniedException("Roster read permission and resource scope are required.");
        }
    }

    private boolean canReadAssignment(Authentication actor, Long employeeId, LocalDate date) {
        if (authorization.isOrganizationScoped(actor)) return true;
        if (Objects.equals(authorization.ownEmployeeId(actor), employeeId)) return true;
        Set<Long> scopes = authorization.teamScopes(actor);
        if (scopes.isEmpty() || date == null) return false;
        return memberships.findEffectiveOn(date).stream()
                .anyMatch(m -> m.getEmployeeId().equals(employeeId) && scopes.contains(m.getTeamId()));
    }

    private void appendAudit(Authentication actor, String action, String targetType, Long targetId,
                             String before, String after) {
        LocalDateTime at = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(accountFor(actor).getId(), "USER", action, targetType, targetId, at,
                null, null, before, after, "roster", at);
    }

    private Long idempotentResult(String type, long resourceId, String key) {
        List<Long> results = jdbc.query("""
                select result_resource_id from roster_operation_idempotency
                where idempotency_key = ? and operation_type = ? and resource_id = ?
                """, (rs, row) -> rs.getLong(1), key, type, resourceId);
        if (!results.isEmpty()) return results.getFirst();
        Integer count = jdbc.queryForObject("select count(*) from roster_operation_idempotency where idempotency_key = ?",
                Integer.class, key);
        if (count != null && count > 0) {
            throw new OrganizationService.InvalidOrganizationState("Idempotency key was already used for a different operation.");
        }
        return null;
    }

    private static void validateIdempotencyKey(String key) {
        if (key == null || key.length() < 8 || key.length() > 128) {
            throw new OrganizationService.OrganizationValidationException("Idempotency-Key must contain 8 to 128 characters.");
        }
    }

    private static void verifyVersion(String header, RosterVersion version) {
        if (header == null || !header.replace("\"", "").equals(Long.toString(version.getRowVersion()))) {
            throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
        }
    }

    private static void ensureDraft(RosterVersion version) {
        if (version.getStatus() != RosterVersion.Status.DRAFT && version.getStatus() != RosterVersion.Status.REVIEWED) {
            throw new OrganizationService.InvalidOrganizationState("Only draft roster versions can be modified.");
        }
    }

    private static Map<Long, Long> longMap(List<Object[]> rows) {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : rows) result.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        return result;
    }

    private static Map<Long, LocalDate> dateMap(List<Object[]> rows) {
        Map<Long, LocalDate> result = new HashMap<>();
        for (Object[] row : rows) {
            Object value = row[1];
            LocalDate date = value instanceof Date sqlDate ? sqlDate.toLocalDate()
                    : value instanceof java.time.LocalDate localDate ? localDate : null;
            if (date != null) result.put(((Number) row[0]).longValue(), date);
        }
        return result;
    }

    private static String fingerprint(List<SlotWork> work, Set<Long> candidates, Map<Long, Long> credits,
                                      Map<Long, LocalDate> lastDates, Map<Long, Employee> employees) {
        StringBuilder canonical = new StringBuilder("policy=").append(POLICY_VERSION);
        for (SlotWork item : work) {
            canonical.append('|').append(item.holiday().getId()).append(':')
                    .append(item.holiday().getHolidayDate()).append(':')
                    .append(item.slot().getSlotType()).append(':').append(item.slot().getSlotNumber());
            item.candidates().forEach(c -> canonical.append(':').append(c.employee().getEmployeeCode())
                    .append('@').append(c.teamId()).append('#').append(c.credits()).append('/')
                    .append(c.lastPrimaryDate()));
        }
        candidates.stream().sorted().forEach(id -> canonical.append("|candidate:")
                .append(employees.get(id).getEmployeeCode()).append('#').append(credits.getOrDefault(id, 0L))
                .append('/').append(lastDates.get(id)));
        return sha256(canonical.toString());
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the runtime.", ex);
        }
    }

    private GenerationResult generationResult(GenerationRun run, RosterVersion version) {
        List<String> explanation = run.getExplanations() == null || run.getExplanations().isBlank()
                ? List.of() : run.getExplanations().lines().toList();
        Map<Long, int[]> counts = new LinkedHashMap<>();
        jdbc.queryForList("""
                select holiday_id, primary_count, standby_count
                from roster_holiday_requirement_snapshot where roster_version_id = ?
                """, version.getId()).forEach(row -> counts.put(((Number) row.get("holiday_id")).longValue(),
                new int[]{((Number) row.get("primary_count")).intValue(), ((Number) row.get("standby_count")).intValue(), 0, 0}));
        for (Assignment assignment : assignments.findByRosterVersionIdOrderById(version.getId())) {
            RosterSlot slot = slots.findById(assignment.getRosterSlotId()).orElseThrow();
            int[] values = counts.get(assignment.getHolidayId());
            if (values != null) values[slot.getSlotType() == RosterSlot.Type.PRIMARY ? 2 : 3]++;
        }
        List<StaffingGap> gaps = new ArrayList<>();
        counts.forEach((holidayId, values) -> {
            if (values[2] < values[0]) gaps.add(new StaffingGap(holidayId, values[0], values[2],
                    "Insufficient eligible and available employees for all Primary slots."));
            if (values[3] < values[1]) gaps.add(new StaffingGap(holidayId, values[0], values[2],
                    "Insufficient eligible and available employees for all Standby slots."));
        });
        return new GenerationResult(run.getId(), version, run.getFeasibilitySummary(), gaps, explanation);
    }

    private void notifyPublishedAssignments(RosterVersion version, List<Assignment> rosterAssignments, Instant now) {
        LocalDateTime timestamp = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        for (Assignment assignment : rosterAssignments) {
            accounts.findByEmployeeId(assignment.getEmployeeId()).ifPresent(account -> {
                boolean cancelled = assignment.getStatus() == Assignment.Status.CANCELLED;
                String event = cancelled ? "ROSTER_ASSIGNMENT_CANCELLED" : "ROSTER_PUBLISHED";
                notificationOutbox.append("roster-v" + version.getId() + "-assignment-"
                                + assignment.getId() + "-" + event,
                        event, "ASSIGNMENT", assignment.getId(), account.getId(), null,
                        account.getEmail(), event, cancelled
                                ? "Your assignment was cancelled in a published roster revision."
                                : "A roster containing your assignment has been published.",
                        "PENDING", (short) 0, timestamp, timestamp, timestamp);
            });
        }
    }

    public enum RevisionChangeType { ASSIGNMENT, DATE, STAFFING, CANCELLATION }

    public record RevisionChange(Long holidayId, RevisionChangeType changeType,
                                 LocalDate holidayDate, Integer primaryCount,
                                 Integer standbyCount, Long employeeId,
                                 RosterSlot.Type slotType, Integer slotNumber,
                                 Boolean cancelled) { }

    record Candidate(Employee employee, Long teamId, long credits, LocalDate lastPrimaryDate) { }
    record SlotWork(RosterSlot slot, Holiday holiday, List<Candidate> candidates) { }

    static final class Allocator {
        enum SearchStatus { OPTIMAL, FEASIBLE, TIME_LIMIT_REACHED, INFEASIBLE, FAILED }
        private final List<SlotWork> work;
        private final List<Long> fairnessEmployeeIds;
        private final Map<Long, Long> historicalCredits;
        private final Map<Long, LocalDate> lastDates;
        private final LocalDate recencyAnchor;
        private final String fingerprint;
        private final Candidate[] current;
        private final int nodeLimit;
        private final long timeLimitMillis;
        private Candidate[] best;
        private Score bestScore;
        private int currentAssigned;
        private int currentPrimaryAssigned;
        private int bestAssigned = -1;
        private int bestPrimaryAssigned = -1;
        private final Map<Long, Set<Long>> usedByHoliday = new HashMap<>();
        private int searchNodes;
        private long searchStartedMillis;
        private SearchStatus searchStatus = SearchStatus.OPTIMAL;

        Allocator(List<SlotWork> work, Map<Long, Long> historicalCredits,
                  Map<Long, LocalDate> lastDates, LocalDate recencyAnchor, String fingerprint) {
            this(work, historicalCredits, lastDates, recencyAnchor, fingerprint,
                    SEARCH_NODE_LIMIT, SEARCH_TIME_LIMIT_MILLIS);
        }

        Allocator(List<SlotWork> work, Map<Long, Long> historicalCredits,
                  Map<Long, LocalDate> lastDates, LocalDate recencyAnchor, String fingerprint,
                  int nodeLimit, long timeLimitMillis) {
            this.work = work;
            this.nodeLimit = nodeLimit;
            this.timeLimitMillis = timeLimitMillis;
            fairnessEmployeeIds = work.stream()
                    .filter(slot -> slot.slot().getSlotType() == RosterSlot.Type.PRIMARY)
                    .flatMap(slot -> slot.candidates().stream())
                    .map(candidate -> candidate.employee().getId())
                    .distinct().sorted().toList();
            this.historicalCredits = historicalCredits;
            this.lastDates = lastDates;
            this.recencyAnchor = recencyAnchor;
            this.fingerprint = fingerprint;
            current = new Candidate[work.size()];
        }

        /**
         * Solves slot assignments using bounded deterministic branch-and-bound search.
         * Lexicographic objective order:
         * 1) Maximize filled PRIMARY slots,
         * 2) Maximize total filled slots (PRIMARY + STANDBY),
         * 3) Minimize descending vector of total PRIMARY credits (min-max fairness),
         * 4) Maximize same-team PRIMARY pairs on multi-slot holidays,
         * 5) Maximize days since each candidate's last published PRIMARY duty,
         * 6) Deterministic SHA-256 tie-breaker on input fingerprint + slot + employeeCode.
         */
        Candidate[] solve() {
            searchStartedMillis = System.nanoTime();
            searchNodes = 0;
            boolean completed = false;
            try {
                search(0);
                completed = true;
            } finally {
                if (!completed) searchStatus = SearchStatus.FAILED;
            }
            if (searchStatus == SearchStatus.OPTIMAL && bestAssigned < work.size()) {
                searchStatus = SearchStatus.INFEASIBLE;
            }
            return best == null ? new Candidate[work.size()] : best;
        }

        SearchStatus searchStatus() {
            return searchStatus;
        }

        private void search(int index) {
            if (searchNodes >= nodeLimit) {
                searchStatus = SearchStatus.FEASIBLE;
                return;
            }
            if (System.nanoTime() - searchStartedMillis >= timeLimitMillis * 1_000_000L) {
                searchStatus = SearchStatus.TIME_LIMIT_REACHED;
                return;
            }
            searchNodes++;
            int remainingPrimarySlots = countRemainingPrimarySlots(index);
            if (currentPrimaryAssigned + remainingPrimarySlots < bestPrimaryAssigned) return;
            if (currentPrimaryAssigned + remainingPrimarySlots == bestPrimaryAssigned
                    && currentAssigned + work.size() - index < bestAssigned) return;
            if (cannotImproveFairness(index)) return;
            if (index == work.size()) {
                Score score = score();
                if (best == null || currentPrimaryAssigned > bestPrimaryAssigned
                        || (currentPrimaryAssigned == bestPrimaryAssigned && currentAssigned > bestAssigned)
                        || (currentPrimaryAssigned == bestPrimaryAssigned && currentAssigned == bestAssigned
                        && compare(score, bestScore) < 0)) {
                    best = current.clone();
                    bestScore = score;
                    bestAssigned = currentAssigned;
                    bestPrimaryAssigned = currentPrimaryAssigned;
                }
                return;
            }
            SlotWork slot = work.get(index);
            Set<Long> used = usedByHoliday.computeIfAbsent(slot.holiday().getId(), ignored -> new HashSet<>());
            List<Candidate> orderedCandidates = slot.candidates().stream()
                    .sorted(Comparator.comparingLong((Candidate c) -> projectedCredits(c.employee().getId(),
                                    index, c))
                            .thenComparing(c -> c.employee().getEmployeeCode()))
                    .toList();
            for (Candidate candidate : orderedCandidates) {
                if (!used.add(candidate.employee().getId())) continue;
                current[index] = candidate;
                currentAssigned++;
                boolean primary = slot.slot().getSlotType() == RosterSlot.Type.PRIMARY;
                if (primary) currentPrimaryAssigned++;
                search(index + 1);
                if (primary) currentPrimaryAssigned--;
                currentAssigned--;
                current[index] = null;
                used.remove(candidate.employee().getId());
                if (searchStatus != SearchStatus.OPTIMAL) return;
            }
            current[index] = null;
            search(index + 1);
        }

        private int countRemainingPrimarySlots(int index) {
            int count = 0;
            for (int i = index; i < work.size(); i++) {
                if (work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) count++;
            }
            return count;
        }

        private boolean cannotImproveFairness(int index) {
            if (bestScore == null
                    || currentPrimaryAssigned + countRemainingPrimarySlots(index) != bestPrimaryAssigned
                    || currentAssigned + work.size() - index != bestAssigned) return false;
            Set<Long> remainingPrimaryCandidates = new HashSet<>();
            int remainingPrimarySlots = 0;
            for (int i = index; i < work.size(); i++) {
                if (work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) {
                    remainingPrimarySlots++;
                    work.get(i).candidates().forEach(c -> remainingPrimaryCandidates.add(c.employee().getId()));
                }
            }
            Map<Long, Long> optimisticTotals = new HashMap<>();
            for (Long employeeId : fairnessEmployeeIds) {
                optimisticTotals.put(employeeId, historicalCredits.getOrDefault(employeeId, 0L));
            }
            for (int i = 0; i < index; i++) {
                Candidate selected = current[i];
                if (selected != null && work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) {
                    optimisticTotals.merge(selected.employee().getId(), 1L, Long::sum);
                }
            }
            for (int i = 0; i < remainingPrimarySlots && !remainingPrimaryCandidates.isEmpty(); i++) {
                Long leastLoaded = remainingPrimaryCandidates.stream()
                        .min(Comparator.comparingLong((Long id) -> optimisticTotals.getOrDefault(id, 0L))
                                .thenComparingLong(Long::longValue)).orElseThrow();
                optimisticTotals.merge(leastLoaded, 1L, Long::sum);
            }
            List<Long> lowerBound = optimisticTotals.values().stream().sorted(Comparator.reverseOrder()).toList();
            return compareLongLists(lowerBound, bestScore.fairness(), false) > 0;
        }

        private long projectedCredits(Long employeeId, int index, Candidate candidate) {
            long total = historicalCredits.getOrDefault(employeeId, 0L);
            for (int i = 0; i < index; i++) {
                Candidate selected = current[i];
                if (selected != null && selected.employee().getId().equals(employeeId)
                        && work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) total++;
            }
            if (work.get(index).slot().getSlotType() == RosterSlot.Type.PRIMARY) return total;
            return total + Math.max(0, candidate.credits() - historicalCredits.getOrDefault(employeeId, 0L));
        }

        private Score score() {
            Map<Long, Long> totals = new HashMap<>();
            for (Long employeeId : fairnessEmployeeIds) totals.put(employeeId, historicalCredits.getOrDefault(employeeId, 0L));
            for (int i = 0; i < work.size(); i++) {
                Candidate candidate = current[i];
                if (candidate != null && work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) {
                    totals.merge(candidate.employee().getId(), 1L, Long::sum);
                }
            }
            List<Long> fairness = totals.values().stream().sorted(Comparator.reverseOrder()).toList();
            long sameTeamPairs = 0;
            Map<Long, List<Candidate>> primaryByHoliday = new HashMap<>();
            for (int i = 0; i < work.size(); i++) {
                Candidate candidate = current[i];
                if (candidate != null && work.get(i).slot().getSlotType() == RosterSlot.Type.PRIMARY) {
                    primaryByHoliday.computeIfAbsent(work.get(i).holiday().getId(), ignored -> new ArrayList<>()).add(candidate);
                }
            }
            for (List<Candidate> holidayCandidates : primaryByHoliday.values()) {
                for (int i = 0; i < holidayCandidates.size(); i++) {
                    for (int j = i + 1; j < holidayCandidates.size(); j++) {
                        Long team = holidayCandidates.get(i).teamId();
                        if (team != null && team.equals(holidayCandidates.get(j).teamId())) sameTeamPairs++;
                    }
                }
            }
            List<Long> recency = fairnessEmployeeIds.stream().map(id -> {
                LocalDate date = lastDates.get(id);
                return date == null ? Long.MAX_VALUE : ChronoUnit.DAYS.between(date, recencyAnchor);
            }).sorted().toList();
            StringBuilder stable = new StringBuilder();
            for (int i = 0; i < work.size(); i++) {
                Candidate candidate = current[i];
                if (candidate != null) stable.append(sha256(fingerprint + "|1|" + slotKey(work.get(i))
                        + "|" + candidate.employee().getEmployeeCode()));
            }
            return new Score(fairness, sameTeamPairs, recency, stable.toString());
        }

        private int compare(Score left, Score right) {
            int result = compareLongLists(left.fairness(), right.fairness(), false);
            if (result != 0) return result;
            result = Long.compare(right.sameTeamPairs(), left.sameTeamPairs());
            if (result != 0) return result;
            result = compareLongLists(left.recency(), right.recency(), true);
            if (result != 0) return result;
            return left.stableTieBreak().compareTo(right.stableTieBreak());
        }

        private static int compareLongLists(List<Long> left, List<Long> right, boolean descending) {
            for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
                int compare = Long.compare(left.get(i), right.get(i));
                if (compare != 0) return descending ? -compare : compare;
            }
            return Integer.compare(left.size(), right.size());
        }

        private static String slotKey(SlotWork slot) {
            return slot.holiday().getId() + ":" + slot.slot().getSlotType() + ":" + slot.slot().getSlotNumber();
        }

        List<String> explanations(Candidate[] solution) {
            List<String> result = new ArrayList<>();
            result.add("Search termination status: " + searchStatus + ".");
            result.add(searchStatus == SearchStatus.OPTIMAL || searchStatus == SearchStatus.INFEASIBLE
                    ? "Allocation policy 1 completed exhaustive deterministic search across the complete period."
                    : "Search stopped before exhaustive completion; global optimality is not proven.");
            result.add("Comparator: maximize filled Primary slots, then total filled slots including Standby; minimize the descending effective-Primary-credit vector over employees eligible for a selected Primary slot; maximize same-team Primary pairs; maximize the recency vector; then apply the stable SHA-256 tie-break.");
            for (int i = 0; i < solution.length; i++) {
                SlotWork slot = work.get(i);
                Candidate candidate = solution[i];
                result.add(candidate == null
                        ? "Holiday " + slot.holiday().getId() + " " + slot.slot().getSlotType() + " #" + slot.slot().getSlotNumber() + " is unfilled: no feasible employee remained."
                        : "Holiday " + slot.holiday().getId() + " " + slot.slot().getSlotType() + " #" + slot.slot().getSlotNumber()
                        + " allocated to employee " + candidate.employee().getEmployeeCode()
                        + (candidate.teamId() == null ? " (no effective team)." : " (effective team " + candidate.teamId() + ")."));
            }
            return result;
        }

        private record Score(List<Long> fairness, long sameTeamPairs, List<Long> recency, String stableTieBreak) { }
    }

    @Transactional
    public ReconciliationResult reconcileExistingHolidays(long periodId, Authentication actor) {
        requireOrganizationPermission(actor, "ROSTER.GENERATE");
        RosterPeriod period = periods.findByIdForUpdate(periodId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster period not found."));
        if (period.getStatus() == RosterPeriod.Status.CLOSED) {
            throw new OrganizationService.InvalidOrganizationState("Closed roster periods cannot be reconciled.");
        }
        Instant now = clock.instant();
        syncRecurringHolidaysForPeriod(period, now);
        int linksCreated = 0;
        if (jdbc != null) {
            linksCreated = jdbc.update("""
                    insert ignore into roster_period_holiday (roster_period_id, holiday_id, created_at_utc)
                    select ?, h.id, ?
                    from holiday h
                    where h.status = 'ACTIVE'
                      and h.holiday_date between ? and ?
                    """, period.getId(), LocalDateTime.ofInstant(now, ZoneOffset.UTC),
                    Date.valueOf(period.getStartDate()), Date.valueOf(period.getEndDate()));
        }
        List<Holiday> activeHolidays = loadAssociatedActiveHolidays(period);
        if (activeHolidays.isEmpty()) {
            return new ReconciliationResult(period.getId(), 0, 0, 0, 0, 0, 0,
                    null, null, "NO_ACTIVE_HOLIDAYS", linksCreated, 0, List.of());
        }

        RosterVersion currentPublished = versions
                .findByRosterPeriodIdAndStatusOrderByVersionNumberDesc(periodId, RosterVersion.Status.PUBLISHED)
                .stream().findFirst().orElse(null);

        Map<Long, List<Long>> preservedAssignments = new LinkedHashMap<>();
        int alreadyFullyAssigned = 0;
        int preservedAssignmentsCount = 0;
        int missingPrimaryBefore = 0;
        int missingStandbyBefore = 0;

        if (currentPublished != null) {
            Map<Long, RosterSlot> slotById = new HashMap<>();
            slots.findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(currentPublished.getId())
                    .forEach(s -> slotById.put(s.getId(), s));
            Map<Long, List<Long>> existingPrimary = new HashMap<>();
            Map<Long, List<Long>> existingStandby = new HashMap<>();
            for (Assignment a : assignments.findByRosterVersionIdOrderById(currentPublished.getId())) {
                if (a.getStatus() != Assignment.Status.PUBLISHED && a.getStatus() != Assignment.Status.CURRENT) continue;
                RosterSlot slot = slotById.get(a.getRosterSlotId());
                if (slot == null) continue;
                Employee emp = employees.findById(a.getEmployeeId()).orElse(null);
                Holiday h = activeHolidays.stream().filter(x -> x.getId().equals(a.getHolidayId())).findFirst().orElse(null);
                if (emp == null || h == null || !eligible(emp, h.getHolidayDate()) || isUnavailable(emp.getId(), h.getHolidayDate())) {
                    continue;
                }
                if (slot.getSlotType() == RosterSlot.Type.PRIMARY) {
                    existingPrimary.computeIfAbsent(a.getHolidayId(), k -> new ArrayList<>()).add(a.getEmployeeId());
                } else {
                    existingStandby.computeIfAbsent(a.getHolidayId(), k -> new ArrayList<>()).add(a.getEmployeeId());
                }
            }
            for (Holiday h : activeHolidays) {
                List<Long> pList = existingPrimary.getOrDefault(h.getId(), List.of());
                List<Long> sList = existingStandby.getOrDefault(h.getId(), List.of());
                if (pList.size() >= h.getPrimaryCount() && sList.size() >= h.getStandbyCount()) {
                    alreadyFullyAssigned++;
                    List<Long> ordered = new ArrayList<>();
                    ordered.addAll(pList.subList(0, h.getPrimaryCount()));
                    ordered.addAll(sList.subList(0, h.getStandbyCount()));
                    preservedAssignments.put(h.getId(), ordered);
                    preservedAssignmentsCount += ordered.size();
                } else {
                    missingPrimaryBefore += Math.max(0, h.getPrimaryCount() - pList.size());
                    missingStandbyBefore += Math.max(0, h.getStandbyCount() - sList.size());
                }
            }
        } else {
            for (Holiday h : activeHolidays) {
                missingPrimaryBefore += h.getPrimaryCount();
                missingStandbyBefore += h.getStandbyCount();
            }
        }

        if (currentPublished != null && alreadyFullyAssigned == activeHolidays.size()) {
            return new ReconciliationResult(period.getId(), activeHolidays.size(), alreadyFullyAssigned,
                    0, 0, 0, 0, currentPublished.getId(), currentPublished.getVersionNumber(),
                    "ALREADY_UP_TO_DATE", linksCreated, preservedAssignmentsCount, List.of());
        }

        GenerationResult genResult = generate(periodId, "REC-" + java.util.UUID.randomUUID(),
                null, null, actor, preservedAssignments, Map.of());
        if (!genResult.unresolvedGaps().isEmpty()) {
            int remaining = genResult.unresolvedGaps().stream()
                    .mapToInt(g -> Math.max(0, g.requiredPrimaryCount() - g.assignedPrimaryCount()))
                    .sum();
            List<String> skippedReasons = genResult.unresolvedGaps().stream()
                    .map(g -> "Holiday #" + g.holidayId() + ": " + g.message())
                    .distinct()
                    .toList();
            return new ReconciliationResult(period.getId(), activeHolidays.size(), alreadyFullyAssigned,
                    0, 0, genResult.unresolvedGaps().size(), remaining,
                    null, null, "INCOMPLETE_STAFFING_GAP", linksCreated, preservedAssignmentsCount, skippedReasons);
        }
        RosterVersion published = publish(genResult.rosterVersion().getId(),
                "\"" + genResult.rosterVersion().getRowVersion() + "\"",
                "PUB-" + java.util.UUID.randomUUID(), actor);
        appendAudit(actor, "EXISTING_HOLIDAYS_RECONCILED", "ROSTER_PERIOD", period.getId(), null,
                "holidaysProcessed=" + activeHolidays.size() + ";publishedVersion=" + published.getVersionNumber());
        return new ReconciliationResult(period.getId(), activeHolidays.size(), alreadyFullyAssigned,
                missingPrimaryBefore, missingStandbyBefore, 0, 0,
                published.getId(), published.getVersionNumber(), "PUBLISHED",
                linksCreated, preservedAssignmentsCount, List.of());
    }

    @Transactional(readOnly = true)
    public AssignmentExplanationView getAssignmentExplanation(long assignmentId, Authentication actor) {
        requireRosterRead(actor);
        Assignment assignment = assignments.findById(assignmentId)
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Assignment not found."));
        RosterSlot slot = slots.findById(assignment.getRosterSlotId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster slot not found."));
        RosterVersion version = versions.findById(assignment.getRosterVersionId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Roster version not found."));
        Holiday holiday = holidays.findById(assignment.getHolidayId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Holiday not found."));
        Employee employee = employees.findById(assignment.getEmployeeId())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound("Employee not found."));
        if (!canReadAssignment(actor, assignment.getEmployeeId(), holiday.getHolidayDate())) {
            throw new AccessDeniedException("Assignment is outside your permitted scope.");
        }
        AssignmentExplanation stored = assignmentExplanations == null
                ? null : assignmentExplanations.findByAssignmentId(assignmentId).orElse(null);
        if (stored == null) {
            return new AssignmentExplanationView(
                    assignmentId,
                    version.getId(),
                    version.getVersionNumber(),
                    holiday.getId(),
                    holiday.getName(),
                    holiday.getHolidayDate(),
                    employee.getId(),
                    employee.getDisplayName(),
                    employee.getEmployeeCode(),
                    slot.getSlotType().name(),
                    assignment.getOrigin().name(),
                    false,
                    "Explanation unavailable for this historical assignment",
                    null,
                    null,
                    0L,
                    false,
                    null,
                    0,
                    List.of(),
                    List.of());
        }
        return new AssignmentExplanationView(
                assignmentId,
                stored.getRosterVersionId(),
                version.getVersionNumber(),
                stored.getHolidayId(),
                holiday.getName(),
                holiday.getHolidayDate(),
                stored.getEmployeeId(),
                employee.getDisplayName(),
                employee.getEmployeeCode(),
                stored.getSlotType(),
                stored.getAssignmentOrigin(),
                true,
                null,
                stored.getDecisionTimestampUtc(),
                stored.getEligibilityResult(),
                stored.getFairnessCreditsBefore(),
                stored.isSameTeamPaired(),
                stored.getDaysSinceLastPrimary(),
                stored.getEligibleCandidateCount(),
                parseJsonStringList(stored.getSelectionReasonsJson()),
                parseCompetingCandidates(stored.getCompetingCandidatesJson()));
    }

    private void persistAssignmentExplanations(
            List<Assignment> generated,
            List<SlotWork> work,
            Candidate[] solution,
            Map<Long, List<Long>> manualAssignments,
            Map<Long, Long> credits,
            Map<Long, LocalDate> lastDates,
            Instant now) {
        if (assignmentExplanations == null || generated.isEmpty()) return;
        Map<Long, Assignment> bySlotId = new HashMap<>();
        for (Assignment a : generated) {
            bySlotId.put(a.getRosterSlotId(), a);
        }
        Map<Long, Set<Long>> primaryTeamsByHoliday = new HashMap<>();
        Map<Long, Set<Long>> assignedEmployeesByHoliday = new HashMap<>();
        for (int i = 0; i < work.size(); i++) {
            SlotWork sw = work.get(i);
            Assignment a = bySlotId.get(sw.slot().getId());
            if (a == null) continue;
            assignedEmployeesByHoliday.computeIfAbsent(sw.holiday().getId(), ignored -> new HashSet<>())
                    .add(a.getEmployeeId());
            if (sw.slot().getSlotType() == RosterSlot.Type.PRIMARY && solution[i] != null && solution[i].teamId() != null) {
                primaryTeamsByHoliday.computeIfAbsent(sw.holiday().getId(), ignored -> new HashSet<>())
                        .add(solution[i].teamId());
            }
        }
        List<AssignmentExplanation> records = new ArrayList<>();
        for (int i = 0; i < work.size(); i++) {
            SlotWork sw = work.get(i);
            Assignment a = bySlotId.get(sw.slot().getId());
            if (a == null) continue;
            boolean isManual = a.getOrigin() == Assignment.Origin.MANUAL
                    || (manualAssignments != null && manualAssignments.containsKey(sw.holiday().getId())
                    && !manualAssignments.get(sw.holiday().getId()).isEmpty());
            Candidate selected = solution[i];
            Employee emp = selected != null && selected.employee().getId().equals(a.getEmployeeId())
                    ? selected.employee()
                    : employees.findById(a.getEmployeeId()).orElse(null);
            if (emp == null) continue;
            long creditsBefore = credits.getOrDefault(emp.getId(), 0L);
            LocalDate lastPrimary = lastDates.get(emp.getId());
            Long daysSinceLast = lastPrimary == null ? null : ChronoUnit.DAYS.between(lastPrimary, sw.holiday().getHolidayDate());
            Long selectedTeamId = selected != null ? selected.teamId() : null;
            boolean sameTeamPaired = sw.slot().getSlotType() == RosterSlot.Type.PRIMARY
                    && selectedTeamId != null
                    && primaryTeamsByHoliday.getOrDefault(sw.holiday().getId(), Set.of()).contains(selectedTeamId)
                    && work.stream().filter(w -> w.holiday().getId().equals(sw.holiday().getId())
                            && w.slot().getSlotType() == RosterSlot.Type.PRIMARY).count() > 1;
            List<String> reasons = new ArrayList<>();
            reasons.add("Employee is ACTIVE and not an excluded ADMIN account.");
            reasons.add("Employee is rotation-eligible on " + sw.holiday().getHolidayDate() + ".");
            reasons.add("Employee has no approved UNAVAILABLE conflict on " + sw.holiday().getHolidayDate() + ".");
            reasons.add("Employee has no conflicting slot assignment on this holiday.");
            reasons.add("Published PRIMARY credits prior to this run: " + creditsBefore + ".");
            reasons.add(daysSinceLast == null
                    ? "No prior published PRIMARY duty recorded (highest recency priority)."
                    : "Days since last published PRIMARY duty: " + daysSinceLast + ".");
            if (isManual) {
                reasons.add("Selected via explicit manual or preserved assignment override.");
            } else {
                reasons.add("Selected by deterministic branch-and-bound optimization (maximizing coverage, minimizing max PRIMARY credits, favoring same-team pairing, maximizing days since last duty, then deterministic SHA-256 tie-break).");
            }
            List<CompetingCandidateNote> competing = new ArrayList<>();
            Set<Long> usedOnHoliday = assignedEmployeesByHoliday.getOrDefault(sw.holiday().getId(), Set.of());
            for (Candidate cand : sw.candidates()) {
                if (cand.employee().getId().equals(emp.getId())) continue;
                if (competing.size() >= 8) break;
                String note;
                if (isManual) {
                    note = "Not selected because an explicit manual/preserved employee was chosen.";
                } else if (usedOnHoliday.contains(cand.employee().getId())) {
                    note = "Assigned to another slot on this same holiday (single-slot-per-holiday rule).";
                } else if (cand.credits() > creditsBefore) {
                    note = "Higher prior PRIMARY credits (" + cand.credits() + " vs " + creditsBefore + ").";
                } else if (cand.credits() == creditsBefore) {
                    note = "Equal prior PRIMARY credits (" + cand.credits() + "); ranked lower on global fairness, team pairing, recency, or deterministic tie-break.";
                } else {
                    note = "Ranked lower in global multi-holiday fairness/coverage optimization (credits: " + cand.credits() + ").";
                }
                competing.add(new CompetingCandidateNote(
                        cand.employee().getId(),
                        cand.employee().getDisplayName(),
                        cand.employee().getEmployeeCode(),
                        cand.credits(),
                        note));
            }
            records.add(new AssignmentExplanation(
                    a.getId(),
                    a.getRosterVersionId(),
                    a.getHolidayId(),
                    a.getEmployeeId(),
                    sw.slot().getSlotType().name(),
                    a.getOrigin().name(),
                    now,
                    isManual ? "MANUAL_OVERRIDE" : "ELIGIBLE",
                    creditsBefore,
                    sameTeamPaired,
                    daysSinceLast,
                    sw.candidates().size(),
                    toJsonStringList(reasons),
                    toJsonCompeting(competing),
                    now));
        }
        assignmentExplanations.saveAll(records);
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String toJsonStringList(List<String> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(escapeJson(items.get(i))).append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    private static List<String> parseJsonStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        List<String> result = new ArrayList<>();
        String trimmed = json.trim();
        if (trimmed.length() < 2) return List.of();
        String inner = trimmed.substring(1, trimmed.length() - 1);
        if (inner.isBlank()) return List.of();
        boolean inQuote = false;
        boolean escaped = false;
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (escaped) {
                current.append(c == 'n' ? '\n' : c == 'r' ? '\r' : c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                if (inQuote) {
                    result.add(current.toString());
                    current.setLength(0);
                    inQuote = false;
                } else {
                    inQuote = true;
                }
            } else if (inQuote) {
                current.append(c);
            }
        }
        return result;
    }

    private static String toJsonCompeting(List<CompetingCandidateNote> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            CompetingCandidateNote c = items.get(i);
            sb.append("{\"employeeId\":").append(c.employeeId())
                    .append(",\"displayName\":\"").append(escapeJson(c.displayName())).append('"')
                    .append(",\"employeeCode\":\"").append(escapeJson(c.employeeCode())).append('"')
                    .append(",\"creditsBefore\":").append(c.creditsBefore())
                    .append(",\"note\":\"").append(escapeJson(c.note())).append("\"}");
        }
        sb.append(']');
        return sb.toString();
    }

    private static List<CompetingCandidateNote> parseCompetingCandidates(String json) {
        if (json == null || json.isBlank()) return List.of();
        List<CompetingCandidateNote> out = new ArrayList<>();
        int idx = 0;
        while ((idx = json.indexOf("{\"employeeId\":", idx)) >= 0) {
            int end = json.indexOf("}", idx);
            if (end < 0) break;
            String obj = json.substring(idx, end + 1);
            Long empId = extractLong(obj, "\"employeeId\":");
            String name = extractString(obj, "\"displayName\":\"");
            String code = extractString(obj, "\"employeeCode\":\"");
            Long credits = extractLong(obj, "\"creditsBefore\":");
            String note = extractString(obj, "\"note\":\"");
            out.add(new CompetingCandidateNote(
                    empId == null ? 0L : empId,
                    name == null ? "" : name,
                    code == null ? "" : code,
                    credits == null ? 0L : credits,
                    note == null ? "" : note));
            idx = end + 1;
        }
        return out;
    }

    private static Long extractLong(String obj, String key) {
        int start = obj.indexOf(key);
        if (start < 0) return null;
        start += key.length();
        int end = start;
        while (end < obj.length() && (Character.isDigit(obj.charAt(end)) || obj.charAt(end) == '-')) end++;
        try {
            return Long.parseLong(obj.substring(start, end));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String extractString(String obj, String key) {
        int start = obj.indexOf(key);
        if (start < 0) return null;
        start += key.length();
        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        for (int i = start; i < obj.length(); i++) {
            char c = obj.charAt(i);
            if (escaped) {
                sb.append(c == 'n' ? '\n' : c == 'r' ? '\r' : c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public record CompetingCandidateNote(Long employeeId, String displayName, String employeeCode,
                                         long creditsBefore, String note) { }

    public record AssignmentExplanationView(Long assignmentId, Long rosterVersionId, int rosterVersionNumber,
                                            Long holidayId, String holidayName, LocalDate holidayDate,
                                            Long employeeId, String employeeDisplayName, String employeeCode,
                                            String slotType, String assignmentOrigin, boolean available,
                                            String unavailableMessage, Instant decisionTimestampUtc,
                                            String eligibilityResult, long fairnessCreditsBefore,
                                            boolean sameTeamPaired, Long daysSinceLastPrimary,
                                            int eligibleCandidateCount, List<String> selectionReasons,
                                            List<CompetingCandidateNote> competingCandidates) { }

    public record ReconciliationResult(Long periodId, int holidaysProcessed, int alreadyFullyAssigned,
                                       int missingPrimaryFilled, int missingStandbyFilled, int holidaysSkipped,
                                       int unassignedSlotsRemaining, Long publishedVersionId,
                                       Integer publishedVersionNumber, String status,
                                       int linksCreated, int preservedAssignmentsCount,
                                       List<String> skippedReasons) {
        public ReconciliationResult(Long periodId, int holidaysProcessed, int alreadyFullyAssigned,
                                    int missingPrimaryFilled, int missingStandbyFilled, int holidaysSkipped,
                                    int unassignedSlotsRemaining, Long publishedVersionId,
                                    Integer publishedVersionNumber, String status) {
            this(periodId, holidaysProcessed, alreadyFullyAssigned, missingPrimaryFilled, missingStandbyFilled,
                    holidaysSkipped, unassignedSlotsRemaining, publishedVersionId, publishedVersionNumber, status,
                    0, 0, List.of());
        }
    }

    public record GenerationResult(Long generationRunId, RosterVersion rosterVersion, String feasibilitySummary,
                                   List<StaffingGap> unresolvedGaps, List<String> explanations) { }
    public record StaffingGap(Long holidayId, int requiredPrimaryCount, int assignedPrimaryCount, String message) { }
    public record PeriodView(Long id, String periodCode, String periodName, LocalDate startDate, LocalDate endDate,
                             String status, long rowVersion) {
        static PeriodView from(RosterPeriod p) {
            return new PeriodView(p.getId(), p.getPeriodCode(), p.getPeriodName(), p.getStartDate(), p.getEndDate(), p.getStatus().name(), p.getRowVersion());
        }
    }
    public record VersionView(Long id, int versionNumber, String status, long rowVersion, Long parentVersionId) {
        static VersionView from(RosterVersion v) {
            return new VersionView(v.getId(), v.getVersionNumber(), v.getStatus().name(), v.getRowVersion(), v.getParentVersionId());
        }
    }
    public record SlotView(Long id, Long holidayId, String holidayName, LocalDate holidayDate, String slotType,
                           int slotNumber, Long assignmentId) { }
    public record EmployeeCandidate(Long employeeId, String displayName) { }
    public record AssignmentView(Long id, Long rosterVersionId, Long holidayId, String holidayName,
                                 LocalDate holidayDate, String slotType, int slotNumber, Long employeeId,
                                 String employeeDisplayName, String origin, String status, String reason) { }
    public record RosterView(PeriodView period, List<VersionView> versions, List<SlotView> slots,
                             List<AssignmentView> assignments) { }
}
