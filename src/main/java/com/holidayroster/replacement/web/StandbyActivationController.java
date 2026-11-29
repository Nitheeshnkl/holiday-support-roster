package com.holidayroster.replacement.web;

import com.holidayroster.replacement.application.StandbyActivationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
public class StandbyActivationController {
    private final StandbyActivationService service;

    public StandbyActivationController(StandbyActivationService service) {
        this.service = service;
    }

    @PostMapping({"/api/v1/standby-activations", "/api/v2/standby-activations"})
    @ResponseStatus(HttpStatus.CREATED)
    public StandbyActivationService.ActivationView activate(@Valid @RequestBody ActivationInput input,
                                                            Authentication actor) {
        return service.activate(new StandbyActivationService.ActivationInput(
                input.standbyAssignmentId(), input.primaryAssignmentId(), input.reason()), actor);
    }

    public record ActivationInput(@NotNull Long standbyAssignmentId,
                                  @NotNull Long primaryAssignmentId,
                                  @NotBlank @Size(max = 1000) String reason) { }
}
