package com.holidayroster.replacement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.holidayroster.replacement.domain.StandbyVacancy;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StandbyVacancyTest {
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void promotionCreatesAnOpenVacancyAndOnlyExplicitResolutionFillsIt() {
        StandbyVacancy vacancy = new StandbyVacancy(
                1L, 2L, 3L, 4L, 5L, 6L, CREATED_AT);

        assertThat(vacancy.getStatus()).isEqualTo(StandbyVacancy.Status.OPEN);
        assertThat(vacancy.getSelectedEmployeeId()).isNull();

        vacancy.resolve(7L, 8L, "Manager-selected eligible replacement", CREATED_AT.plusSeconds(60));

        assertThat(vacancy.getStatus()).isEqualTo(StandbyVacancy.Status.RESOLVED);
        assertThat(vacancy.getResolvedByUserAccountId()).isEqualTo(7L);
        assertThat(vacancy.getSelectedEmployeeId()).isEqualTo(8L);
        assertThat(vacancy.getResolutionReason()).isEqualTo("Manager-selected eligible replacement");
        assertThat(vacancy.getResolvedAtUtc()).isEqualTo(CREATED_AT.plusSeconds(60));
    }

    @Test
    void rejectsBlankResolutionReasonAndSecondResolution() {
        StandbyVacancy vacancy = new StandbyVacancy(
                1L, 2L, 3L, 4L, 5L, 6L, CREATED_AT);

        assertThatIllegalArgumentException().isThrownBy(
                () -> vacancy.resolve(7L, 8L, "  ", CREATED_AT.plusSeconds(60)));
        vacancy.resolve(7L, 8L, "Manager resolution", CREATED_AT.plusSeconds(60));
        assertThatIllegalStateException().isThrownBy(
                () -> vacancy.resolve(9L, 10L, "Second resolution", CREATED_AT.plusSeconds(120)));
    }
}
