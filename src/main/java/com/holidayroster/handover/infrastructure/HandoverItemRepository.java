package com.holidayroster.handover.infrastructure;

import com.holidayroster.handover.domain.HandoverItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HandoverItemRepository extends JpaRepository<HandoverItem, Long> {
    List<HandoverItem> findByHandoverReportIdOrderByItemOrderAsc(Long reportId);
}
