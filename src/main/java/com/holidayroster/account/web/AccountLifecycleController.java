package com.holidayroster.account.web;

import com.holidayroster.account.application.AccountLifecycleService;
import com.holidayroster.organization.application.OrganizationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
public class AccountLifecycleController {
    private final AccountLifecycleService service;

    public AccountLifecycleController(AccountLifecycleService service) {
        this.service = service;
    }

    @PostMapping({"/api/v1/employees/{employeeId}/invitations",
            "/api/v2/employees/{employeeId}/invitations"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void invite(
            @PathVariable long employeeId,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(min = 8, max = 128) String idempotencyKey,
            Authentication authentication) {
        service.invite(employeeId, idempotencyKey, authentication);
    }

    @PostMapping({"/api/v1/password-reset-requests", "/api/v2/password-reset-requests"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestReset(@Valid @RequestBody PasswordResetRequestInput input,
            HttpServletRequest request) {
        service.requestPasswordReset(input.email(), request.getRemoteAddr());
    }

    @PostMapping({"/api/v1/password-resets", "/api/v2/password-resets"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody PasswordResetInput input) {
        service.resetPassword(input.token(), input.newPassword());
    }

    @PostMapping({"/api/v1/account-activations", "/api/v2/account-activations"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void activate(@Valid @RequestBody AccountActivationInput input) {
        service.activateAccount(input.token(), input.newPassword());
    }

    @PutMapping({"/api/v1/employees/{employeeId}/account-status",
            "/api/v2/employees/{employeeId}/account-status"})
    public ResponseEntity<AccountLifecycleService.AccountStatusView> setStatus(
            @PathVariable long employeeId,
            @RequestHeader("If-Match") @NotBlank String ifMatch,
            @Valid @RequestBody AccountStatusInput input,
            Authentication authentication) {
        AccountLifecycleService.AccountStatusView result =
                service.setAccountStatus(employeeId, input.active(), ifMatch, authentication);
        return ResponseEntity.ok().eTag(OrganizationService.etag(result.rowVersion())).body(result);
    }

    public record PasswordResetRequestInput(@NotBlank @Email @Size(max = 254) String email) { }
    public record PasswordResetInput(@NotBlank String token,
                                    @NotBlank @Size(min = 12, max = 72) String newPassword) { }
    public record AccountActivationInput(@NotBlank String token,
                                         @NotBlank @Size(min = 12, max = 72) String newPassword) { }
    public record AccountStatusInput(@NotNull Boolean active) { }
}
