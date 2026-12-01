package com.holidayroster.roster.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "generation_run")
public class GenerationRun {
    public enum Status { RUNNING, SUCCEEDED, FAILED, PARTIAL }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "roster_version_id", nullable = false)
    private Long rosterVersionId;
    @Column(name = "run_number", nullable = false)
    private int runNumber;
    @Column(name = "algorithm_version", nullable = false, length = 40)
    private String algorithmVersion;
    @Column(name = "policy_version", nullable = false, length = 40)
    private String policyVersion;
    @Column(name = "input_fingerprint_sha256", nullable = false, length = 64)
    private String inputFingerprint;
    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;
    @Enumerated(EnumType.STRING) @Column(name = "run_status", nullable = false, length = 20)
    private Status status;
    @Column(name = "feasibility_summary", columnDefinition = "TEXT")
    private String feasibilitySummary;
    @Column(name = "explanations", columnDefinition = "TEXT")
    private String explanations;
    @Column(name = "created_by_user_account_id", nullable = false)
    private Long createdByUserAccountId;
    @Column(name = "started_at_utc", nullable = false)
    private Instant startedAtUtc;
    @Column(name = "completed_at_utc")
    private Instant completedAtUtc;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected GenerationRun() { }

    public GenerationRun(Long versionId, int number, String algorithm, String policy, String fingerprint,
                         String key, Long actorId, Instant now) {
        rosterVersionId = versionId;
        runNumber = number;
        algorithmVersion = algorithm;
        policyVersion = policy;
        inputFingerprint = fingerprint;
        idempotencyKey = key;
        createdByUserAccountId = actorId;
        startedAtUtc = createdAtUtc = now;
        status = Status.RUNNING;
    }

    public void complete(Status result, String summary, String explanation, Instant now) {
        status = result;
        feasibilitySummary = summary;
        explanations = explanation;
        completedAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getRosterVersionId() { return rosterVersionId; }
    public int getRunNumber() { return runNumber; }
    public String getAlgorithmVersion() { return algorithmVersion; }
    public String getPolicyVersion() { return policyVersion; }
    public Status getStatus() { return status; }
    public String getFeasibilitySummary() { return feasibilitySummary; }
    public String getExplanations() { return explanations; }
    public String getRosterCode() {
        return "RUN-" + String.format(java.util.Locale.ROOT, "%06d", id == null ? 0 : id);
    }
}
