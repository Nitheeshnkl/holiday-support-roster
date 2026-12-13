package com.holidayroster.roster.application;

import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * Central scheduling coordinator invoked after holiday creation, modification, bulk import,
 * and manual assignment requests. Delegates to {@link RosterService#rerunAndPublishAfterHolidayChange}
 * so all scheduling triggers share the same eligibility, preservation, and publication rules.
 */
@Service
public class SchedulingOrchestrator {
    private final RosterService rosters;

    public SchedulingOrchestrator(RosterService rosters) {
        this.rosters = rosters;
    }

    /** Reconciles and republishes all active non-closed roster periods using automatic assignment. */
    public void reconcile(Authentication actor) {
        rosters.rerunAndPublishAfterHolidayChange(actor);
    }

    /** Reconciles active non-closed roster periods with explicit manual employee overrides per holiday. */
    public void reconcile(Authentication actor, Map<Long, java.util.List<Long>> manualAssignments,
                           Map<Long, Long> manualTeamIds) {
        rosters.rerunAndPublishAfterHolidayChange(actor, manualAssignments, manualTeamIds);
    }
}
