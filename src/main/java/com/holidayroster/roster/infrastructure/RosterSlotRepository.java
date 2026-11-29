package com.holidayroster.roster.infrastructure;

import com.holidayroster.roster.domain.RosterSlot;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RosterSlotRepository extends JpaRepository<RosterSlot, Long> {
    List<RosterSlot> findByRosterVersionId(Long rosterVersionId);
    List<RosterSlot> findByRosterVersionIdOrderByHolidayIdAscSlotTypeAscSlotNumberAsc(Long versionId);
    Optional<RosterSlot> findByRosterVersionIdAndHolidayIdAndSlotTypeAndSlotNumber(
            Long versionId, Long holidayId, RosterSlot.Type slotType, int slotNumber);
}
