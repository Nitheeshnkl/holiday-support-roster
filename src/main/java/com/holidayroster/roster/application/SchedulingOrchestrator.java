package com.holidayroster.roster.application;

import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class SchedulingOrchestrator {
    private final RosterService rosters;

    public SchedulingOrchestrator(RosterService rosters) {
        this.rosters = rosters;
    }

    public void reconcile(Authentication actor) {
        rosters.rerunAndPublishAfterHolidayChange(actor);
    }

    public void reconcile(Authentication actor, Map<Long, java.util.List<Long>> manualAssignments,
                           Map<Long, Long> manualTeamIds) {
        rosters.rerunAndPublishAfterHolidayChange(actor, manualAssignments, manualTeamIds);
    }
}
