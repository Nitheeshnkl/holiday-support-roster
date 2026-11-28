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
@Table(name = "roster_slot")
public class RosterSlot {
    public enum Type { PRIMARY, STANDBY }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "roster_version_id", nullable = false)
    private Long rosterVersionId;
    @Column(name = "holiday_id", nullable = false)
    private Long holidayId;
    @Enumerated(EnumType.STRING) @Column(name = "slot_type", nullable = false, length = 12)
    private Type slotType;
    @Column(name = "slot_number", nullable = false, columnDefinition = "SMALLINT UNSIGNED")
    private short slotNumber;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private Instant createdAtUtc;

    protected RosterSlot() { }

    public RosterSlot(Long versionId, Long holidayId, Type type, int number, Instant now) {
        if (number < 1 || number > Short.MAX_VALUE) {
            throw new IllegalArgumentException("slotNumber must be between 1 and 32767.");
        }
        rosterVersionId = versionId;
        this.holidayId = holidayId;
        slotType = type;
        slotNumber = (short) number;
        createdAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getRosterVersionId() { return rosterVersionId; }
    public Long getHolidayId() { return holidayId; }
    public Type getSlotType() { return slotType; }
    public int getSlotNumber() { return Short.toUnsignedInt(slotNumber); }
}
