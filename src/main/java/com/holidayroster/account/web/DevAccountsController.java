package com.holidayroster.account.web;

import com.holidayroster.account.bootstrap.DevRoleAccountsRunner;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes local-development-only test account metadata for the login form selector.
 * This controller bean is never created outside the 'local' Spring profile.
 */
@RestController
@Profile("local")
@ConditionalOnProperty(name = "app.dev.test-accounts.enabled", havingValue = "true")
public class DevAccountsController {

    @Value("${app.dev.test-accounts.password:}")
    private String devPassword;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @GetMapping({"/api/v1/session/dev-accounts", "/api/v2/session/dev-accounts"})
    public DevAccountsResponse devAccounts() {
        if (!DevRoleAccountsRunner.isLocalDevDatabase(datasourceUrl)
                || devPassword == null || devPassword.isBlank()) {
            return new DevAccountsResponse(false, List.of());
        }
        List<DevAccountEntry> list = DevRoleAccountsRunner.SPECS.stream()
                .map(s -> new DevAccountEntry(s.role(), s.email(), s.username(), devPassword))
                .toList();
        return new DevAccountsResponse(true, list);
    }

    public record DevAccountEntry(String role, String email, String username, String password) { }

    public record DevAccountsResponse(boolean enabled, List<DevAccountEntry> accounts) { }
}
