package com.holidayroster.roster.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "assignment_decision_explanation")
public class AssignmentExplanation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "assignment_id", nullable = false, unique = true)
    private Long assignmentId;

    @Column(name = "roster_version_id", nullable = false)
    private Long rosterVersionId;

    @Column(name = "holiday_id", nullable = false)
    private Long holidayId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "slot_type", nullable = false, length = 20)
    private String slotType;

    @Column(name = "assignment_origin", nullable = false, length = 20)
    private String assignmentOrigin;

    @Column(name = "decision_timestamp_utc", nullable = false)
    private Instant decisionTimestampUtc;

    @Column(name = "eligibility_result", nullable = false, length = 40)
    private String eligibilityResult;

    @Column(name = "fairness_credits_before", nullable = false)
    private long fairnessCreditsBefore;

    @Column(name = "same_team_paired", nullable = false)
    private boolean sameTeamPaired;

    @Column(name = "days_since_last_primary")
    private Long daysSinceLastPrimary;

    @Column(name = "eligible_candidate_count", nullable = false)
    private int eligibleCandidateCount;

    @Column(name = "selection_reasons_json", nullable = false, columnDefinition = "TEXT")
    private String selectionReasonsJson;

    @Column(name = "competing_candidates_json", columnDefinition = "TEXT")
    private String competingCandidatesJson;

    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected AssignmentExplanation() { }

    public AssignmentExplanation(
            Long assignmentId,
            Long rosterVersionId,
            Long holidayId,
            Long employeeId,
            String slotType,
            String assignmentOrigin,
            Instant decisionTimestampUtc,
            String eligibilityResult,
            long fairnessCreditsBefore,
            boolean sameTeamPaired,
            Long daysSinceLastPrimary,
            int eligibleCandidateCount,
            String selectionReasonsJson,
            String competingCandidatesJson,
            Instant createdAtUtc) {
        this.assignmentId = assignmentId;
        this.rosterVersionId = rosterVersionId;
        this.holidayId = holidayId;
        this.employeeId = employeeId;
        this.slotType = slotType;
        this.assignmentOrigin = assignmentOrigin;
        this.decisionTimestampUtc = decisionTimestampUtc;
        this.eligibilityResult = eligibilityResult;
        this.fairnessCreditsBefore = fairnessCreditsBefore;
        this.sameTeamPaired = sameTeamPaired;
        this.daysSinceLastPrimary = daysSinceLastPrimary;
        this.eligibleCandidateCount = eligibleCandidateCount;
        this.selectionReasonsJson = selectionReasonsJson;
        this.competingCandidatesJson = competingCandidatesJson;
        this.createdAtUtc = createdAtUtc;
    }

    public Long getId() { return id; }
    public Long getAssignmentId() { return assignmentId; }
    public Long getRosterVersionId() { return rosterVersionId; }
    public Long getHolidayId() { return holidayId; }
    public Long getEmployeeId() { return employeeId; }
    public String getSlotType() { return slotType; }
    public String getAssignmentOrigin() { return assignmentOrigin; }
    public Instant getDecisionTimestampUtc() { return decisionTimestampUtc; }
    public String getEligibilityResult() { return eligibilityResult; }
    public long getFairnessCreditsBefore() { return fairnessCreditsBefore; }
    public boolean isSameTeamPaired() { return sameTeamPaired; }
    public Long getDaysSinceLastPrimary() { return daysSinceLastPrimary; }
    public int getEligibleCandidateCount() { return eligibleCandidateCount; }
    public String getSelectionReasonsJson() { return selectionReasonsJson; }
    public String getCompetingCandidatesJson() { return competingCandidatesJson; }
    public Instant getCreatedAtUtc() { return createdAtUtc; }
}
