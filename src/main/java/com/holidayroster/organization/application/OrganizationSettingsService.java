package com.holidayroster.organization.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.domain.OrganizationSetting;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.OrganizationSettingRepository;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationSettingsService {
    private final OrganizationSettingRepository settings;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;

    public OrganizationSettingsService(OrganizationSettingRepository settings,
            UserAccountRepository accounts, OrganizationAuthorization authorization,
            AuditEventRepository audit, Clock clock) {
        this.settings = settings;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OrganizationSetting get(Authentication actor) {
        requireAdmin(actor, "ORG.USER.READ");
        return settings.findById(1L).orElseThrow(() ->
                new OrganizationService.OrganizationNotFound("Organization settings have not been initialized."));
    }

    @Transactional(readOnly = true)
    public LocalDate organizationLocalDate(Authentication actor) {
        OrganizationSetting setting = get(actor);
        return LocalDate.now(clock.withZone(ZoneId.of(setting.getTimezoneId())));
    }

    @Transactional
    public OrganizationSetting put(String ifMatch, String name, String timezone, String locale,
            Authentication actor) {
        requireAdmin(actor, "ORG.USER.MANAGE");
        OrganizationSetting setting = settings.findByIdForUpdate(1L).orElse(null);
        String before;
        if (setting == null) {
            if (ifMatch != null) {
                throw new OrganizationService.InvalidOrganizationState(
                        "Organization settings do not exist; omit If-Match to initialize them.");
            }
            try {
                setting = settings.save(new OrganizationSetting(name, timezone, locale, clock.instant()));
            } catch (IllegalArgumentException exception) {
                throw new OrganizationService.OrganizationValidationException(exception.getMessage());
            }
            before = null;
        } else {
            if (!OrganizationService.etag(setting.getRowVersion()).equals(ifMatch)) {
                throw new OrganizationService.InvalidOrganizationState("If-Match version is stale.");
            }
            before = reference(setting);
            try {
                setting.update(name, timezone, locale, clock.instant());
            } catch (IllegalArgumentException exception) {
                throw new OrganizationService.OrganizationValidationException(exception.getMessage());
            }
        }
        audit(setting, actor, before);
        return setting;
    }

    private void requireAdmin(Authentication actor, String permission) {
        if (!authorization.hasOrganizationPermission(actor, permission, true)) {
            throw new AccessDeniedException("Organization administrator permission is required.");
        }
    }

    private void audit(OrganizationSetting setting, Authentication actor, String before) {
        UserAccount account = accounts.findByUsernameIgnoreCase(actor.getName())
                .orElseThrow(() -> new AccessDeniedException("Authenticated account attribution is unavailable."));
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
        audit.append(account.getId(), "USER", before == null ? "ORGANIZATION_SETTINGS_INITIALIZED"
                        : "ORGANIZATION_SETTINGS_UPDATED",
                "ORGANIZATION_SETTING", setting.getId(), now, null, null,
                shorten(before), shorten(reference(setting)), "ORGANIZATION", now);
    }

    private static String shorten(String value) {
        return value == null || value.length() <= 255 ? value : value.substring(0, 255);
    }

    private static String reference(OrganizationSetting setting) {
        return "name=" + setting.getOrganizationName() + ";timezone=" + setting.getTimezoneId()
                + ";locale=" + setting.getLocaleCode();
    }
}
