package com.holidayroster.organization.web;

import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationSettingsService;
import com.holidayroster.organization.domain.OrganizationSetting;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;

@Validated
@RestController
@RequestMapping("/api/v2/organization/settings")
public class OrganizationSettingsController {
    private final OrganizationSettingsService service;

    public OrganizationSettingsController(OrganizationSettingsService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<SettingsView> get(Authentication authentication) {
        OrganizationSetting setting = service.get(authentication);
        return ResponseEntity.ok().eTag(OrganizationService.etag(setting.getRowVersion()))
                .body(SettingsView.from(setting, service.organizationLocalDate(authentication)));
    }

    @PutMapping
    public ResponseEntity<SettingsView> put(
            @RequestHeader(value = "If-Match", required = false) String ifMatch,
            @Valid @RequestBody SettingsInput input, Authentication authentication) {
        OrganizationSetting setting = service.put(ifMatch, input.organizationName(),
                input.timezoneId(), input.localeCode(), authentication);
        return ResponseEntity.ok().eTag(OrganizationService.etag(setting.getRowVersion()))
                .body(SettingsView.from(setting, java.time.LocalDate.now(java.time.ZoneId.of(setting.getTimezoneId()))));
    }

    public record SettingsInput(@NotBlank @Size(max = 160) String organizationName,
            @NotBlank @Size(max = 64) String timezoneId,
            @NotBlank @Size(max = 16) String localeCode) { }

    public record SettingsView(Long id, String organizationName, String timezoneId,
            String localeCode, LocalDate organizationLocalDate,
            boolean sundayHoliday, boolean secondSaturdayHoliday,
            boolean fourthSaturdayHoliday, long rowVersion) {
        static SettingsView from(OrganizationSetting setting, LocalDate organizationLocalDate) {
            return new SettingsView(setting.getId(), setting.getOrganizationName(),
                    setting.getTimezoneId(), setting.getLocaleCode(), organizationLocalDate,
                    true, true, true, setting.getRowVersion());
        }
    }
}
