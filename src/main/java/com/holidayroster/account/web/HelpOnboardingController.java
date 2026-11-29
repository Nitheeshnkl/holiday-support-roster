package com.holidayroster.account.web;

import com.holidayroster.account.application.HelpOnboardingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
public class HelpOnboardingController {
    private final HelpOnboardingService service;

    public HelpOnboardingController(HelpOnboardingService service) {
        this.service = service;
    }

    @GetMapping({"/api/v1/onboarding/progress", "/api/v2/onboarding/progress"})
    public HelpOnboardingService.OnboardingView onboarding(Authentication authentication) {
        return service.onboarding(authentication);
    }

    @PatchMapping({"/api/v1/onboarding/progress", "/api/v2/onboarding/progress"})
    public HelpOnboardingService.OnboardingView updateOnboarding(
            @Valid @RequestBody OnboardingInput input,
            Authentication authentication) {
        return service.updateOnboarding(input.walkthroughId(), input.currentStep(),
                input.status(), authentication);
    }

    @GetMapping({"/api/v1/help/articles", "/api/v2/help/articles"})
    public HelpOnboardingService.HelpArticleList listArticles(
            @RequestParam(required = false) @Size(max = 200) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int pageSize,
            Authentication authentication) {
        return service.listHelp(q, categoryId, page, pageSize, authentication);
    }

    @PostMapping({"/api/v1/help/articles", "/api/v2/help/articles"})
    @ResponseStatus(HttpStatus.CREATED)
    public HelpOnboardingService.HelpArticleView createArticle(
            @Valid @RequestBody HelpArticleInput input,
            Authentication authentication) {
        return service.createHelp(input.title(), input.categoryId(), input.visibleRoleCodes(),
                input.summary(), input.content(), input.publicationStatus(), authentication);
    }

    @GetMapping({"/api/v1/help/articles/{articleId}", "/api/v2/help/articles/{articleId}"})
    public HelpOnboardingService.HelpArticleView getArticle(
            @PathVariable long articleId,
            Authentication authentication) {
        return service.getHelp(articleId, authentication);
    }

    @PatchMapping({"/api/v1/help/articles/{articleId}", "/api/v2/help/articles/{articleId}"})
    public HelpOnboardingService.HelpArticleView updateArticle(
            @PathVariable long articleId,
            @Valid @RequestBody HelpArticleInput input,
            Authentication authentication) {
        return service.updateHelp(articleId, input.title(), input.categoryId(),
                input.visibleRoleCodes(), input.summary(), input.content(),
                input.publicationStatus(), authentication);
    }

    public record OnboardingInput(@NotNull Long walkthroughId,
                                  @Min(0) int currentStep,
                                  @NotBlank String status) { }
    public record HelpArticleInput(@NotBlank @Size(max = 200) String title,
                                   @NotNull Long categoryId,
                                   @NotNull List<String> visibleRoleCodes,
                                   @Size(max = 1000) String summary,
                                   @NotBlank @Size(max = 20000) String content,
                                   String publicationStatus) { }
}
