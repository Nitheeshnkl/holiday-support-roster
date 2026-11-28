package com.holidayroster.handover.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(name = "handover_item", uniqueConstraints = @UniqueConstraint(
        name = "uq_handover_item_order", columnNames = {"handover_report_id", "item_order"}))
public class HandoverItem {
    public enum Type { NOTE, CONTACT, REFERENCE, ACTION_REQUIRED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "handover_report_id", nullable = false)
    private Long handoverReportId;
    @Column(name = "item_order", nullable = false, columnDefinition = "SMALLINT UNSIGNED")
    private short itemOrder;
    @Enumerated(EnumType.STRING) @Column(name = "item_type", nullable = false, length = 24)
    private Type itemType;
    @Column(name = "item_title", nullable = false, length = 160)
    private String title;
    @Column(name = "item_content", nullable = false, columnDefinition = "TEXT")
    private String content;
    @Column(name = "created_at_utc", nullable = false, updatable = false)
    private LocalDateTime createdAtUtc;

    protected HandoverItem() { }

    public HandoverItem(Long reportId, int order, Type type, String title, String content, LocalDateTime now) {
        if (order < 1 || order > Short.MAX_VALUE || type == null || title == null || title.isBlank()
                || title.length() > 160 || content == null || content.isBlank() || content.length() > 4000) {
            throw new IllegalArgumentException("Handover item order, type, title, and content are invalid.");
        }
        handoverReportId = reportId;
        itemOrder = (short) order;
        itemType = type;
        this.title = title.trim();
        this.content = content.trim();
        createdAtUtc = now;
    }

    public Long getId() { return id; }
    public Long getHandoverReportId() { return handoverReportId; }
    public int getItemOrder() { return Short.toUnsignedInt(itemOrder); }
    public Type getItemType() { return itemType; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public LocalDateTime getCreatedAtUtc() { return createdAtUtc; }
}
