package com.holidayroster.account.application;

import com.holidayroster.audit.infrastructure.AuditEventRepository;
import com.holidayroster.organization.application.OrganizationService;
import com.holidayroster.organization.application.OrganizationBusinessDatePolicy;
import com.holidayroster.organization.domain.UserAccount;
import com.holidayroster.organization.infrastructure.UserAccountRepository;
import com.holidayroster.shared.security.OrganizationAuthorization;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HelpOnboardingService {
    private final JdbcTemplate jdbc;
    private final UserAccountRepository accounts;
    private final OrganizationAuthorization authorization;
    private final AuditEventRepository audit;
    private final Clock clock;
    private final OrganizationBusinessDatePolicy businessDates;

    @Autowired
    public HelpOnboardingService(JdbcTemplate jdbc, UserAccountRepository accounts,
            OrganizationAuthorization authorization, AuditEventRepository audit, Clock clock,
            OrganizationBusinessDatePolicy businessDates) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
        this.businessDates = businessDates;
    }

    @Transactional(readOnly = true)
    public OnboardingView onboarding(Authentication authentication) {
        UserAccount account = account(authentication);
        List<WalkthroughProgress> walkthroughs = jdbc.query("""
                select w.id, w.title, w.description, w.version_number,
                       ar.role_code, coalesce(p.current_step_number, 0) current_step,
                       coalesce(p.progress_status, 'NOT_STARTED') progress_status
                from walkthrough w
                join app_role ar on ar.id = w.role_id
                join user_role_assignment ura on ura.role_id = ar.id
                  and ura.user_account_id = ?
                  and ura.valid_from <= ?
                  and (ura.valid_to is null or ura.valid_to >= ?)
                left join user_onboarding_progress p
                  on p.walkthrough_id = w.id and p.user_account_id = ?
                  and p.walkthrough_version_number = w.version_number
                where w.content_status = 'PUBLISHED'
                order by w.id
                """, (rs, rowNum) -> {
                    long walkthroughId = rs.getLong("id");
                    List<WalkthroughStepView> steps = jdbc.query("""
                            select step_number, step_title, instruction_text, context_key
                            from walkthrough_step where walkthrough_id = ?
                            order by step_number
                            """, (step, ignored) -> new WalkthroughStepView(
                                    step.getInt("step_number"), step.getString("step_title"),
                                    step.getString("instruction_text"), step.getString("context_key")),
                            walkthroughId);
                    return new WalkthroughProgress(walkthroughId, rs.getString("role_code"),
                            rs.getString("title"), rs.getString("description"),
                            rs.getInt("version_number"), rs.getInt("current_step"),
                            rs.getString("progress_status"), steps);
                }, account.getId(), businessDates.today(), businessDates.today(), account.getId());
        return new OnboardingView(walkthroughs);
    }

    @Transactional
    public OnboardingView updateOnboarding(long walkthroughId, int currentStep, String status,
            Authentication authentication) {
        UserAccount account = account(authentication);
        List<Integer> versions = jdbc.queryForList(
                "select version_number from walkthrough where id = ? and content_status = 'PUBLISHED'",
                Integer.class, walkthroughId);
        if (versions.isEmpty()) throw new OrganizationService.OrganizationNotFound("Walkthrough not found.");
        Integer version = versions.getFirst();
        Integer stepCount = jdbc.queryForObject(
                "select count(*) from walkthrough_step where walkthrough_id = ?",
                Integer.class, walkthroughId);
        if (currentStep < 0 || currentStep > stepCount) {
            throw new OrganizationService.OrganizationValidationException(
                    "currentStep must be between zero and the number of walkthrough steps.");
        }
        if (status == null || !List.of("NOT_STARTED", "IN_PROGRESS", "COMPLETED", "SKIPPED").contains(status)) {
            throw new OrganizationService.OrganizationValidationException(
                    "Unsupported onboarding progress status.");
        }
        LocalDateTime now = utcNow();
        jdbc.update("""
                insert into user_onboarding_progress
                    (user_account_id, walkthrough_id, walkthrough_version_number,
                     current_step_number, progress_status, started_at_utc, completed_at_utc, updated_at_utc)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                on duplicate key update
                    current_step_number = values(current_step_number),
                    progress_status = values(progress_status),
                    started_at_utc = coalesce(started_at_utc, values(started_at_utc)),
                    completed_at_utc = values(completed_at_utc),
                    updated_at_utc = values(updated_at_utc)
                """, account.getId(), walkthroughId, version, currentStep, status,
                status.equals("NOT_STARTED") ? null : now,
                status.equals("COMPLETED") ? now : null, now);
        return onboarding(authentication);
    }

    @Transactional(readOnly = true)
    public HelpArticleList listHelp(String query, Long categoryId, int page, int pageSize,
            Authentication authentication) {
        UserAccount account = account(authentication);
        List<String> roleCodes = jdbc.queryForList("""
                select ar.role_code
                from user_role_assignment ura
                join app_role ar on ar.id = ura.role_id
                where ura.user_account_id = ? and ura.valid_from <= ?
                  and (ura.valid_to is null or ura.valid_to >= ?)
                """, String.class, account.getId(), businessDates.today(), businessDates.today());
        String search = query == null ? null : query.trim();
        int offset = page * pageSize;
        String articleSql =
                "select a.id, a.help_category_id, c.category_name, a.title, a.summary, "
                + "a.body_markdown, a.content_status, a.version_number, a.published_at_utc "
                + "from help_article a "
                + "join help_category c on c.id = a.help_category_id "
                + "join help_article_role har on har.help_article_id = a.id "
                + "join app_role ar on ar.id = har.role_id "
                + "where a.content_status = 'PUBLISHED' and c.is_published = true "
                + "and ar.role_code in (" + placeholders(roleCodes.size()) + ") "
                + "and (? is null or c.id = ?) "
                + "and (? is null or a.title like concat('%', ?, '%') or a.summary like concat('%', ?, '%')) "
                + "group by a.id, a.help_category_id, c.category_name, a.title, a.summary, "
                + "a.body_markdown, a.content_status, a.version_number, a.published_at_utc "
                + "order by a.published_at_utc desc, a.id desc limit ? offset ?";
        List<HelpArticleView> items = roleCodes.isEmpty() ? List.of() : jdbc.query(articleSql,
                (rs, rowNum) -> helpArticle(rs), paramsForArticle(roleCodes, categoryId,
                        search, pageSize, offset));
        long count = roleCodes.isEmpty() ? 0 : jdbc.queryForObject(
                "select count(distinct a.id) from help_article a "
                        + "join help_category c on c.id = a.help_category_id "
                        + "join help_article_role har on har.help_article_id = a.id "
                        + "join app_role ar on ar.id = har.role_id "
                        + "where a.content_status = 'PUBLISHED' and c.is_published = true "
                        + "and ar.role_code in (" + placeholders(roleCodes.size()) + ") "
                        + "and (? is null or c.id = ?) "
                        + "and (? is null or a.title like concat('%', ?, '%') "
                        + "or a.summary like concat('%', ?, '%'))",
                Long.class, paramsForCount(roleCodes, categoryId, search));
        List<HelpCategoryView> categories = jdbc.query("""
                select id, category_code, category_name, display_order
                from help_category where is_published = true order by display_order, category_name
                """, (rs, rowNum) -> new HelpCategoryView(rs.getLong("id"),
                        rs.getString("category_code"), rs.getString("category_name"),
                        rs.getInt("display_order")));
        return new HelpArticleList(items, categories,
                new PageMeta(page, pageSize, count, (int) Math.ceil((double) count / pageSize)));
    }

    @Transactional(readOnly = true)
    public HelpArticleView getHelp(long articleId, Authentication authentication) {
        UserAccount account = account(authentication);
        boolean visible = jdbc.queryForObject("""
                select exists (
                    select 1 from help_article_role har
                    join app_role ar on ar.id = har.role_id
                    join user_role_assignment ura on ura.role_id = ar.id
                    where har.help_article_id = ? and ura.user_account_id = ?
                      and ura.valid_from <= ?
                      and (ura.valid_to is null or ura.valid_to >= ?)
                )
                """, Integer.class, articleId, account.getId(),
                businessDates.today(), businessDates.today()) == 1;
        if (!visible) throw new OrganizationService.OrganizationNotFound("Help article not found.");
        HelpArticleView article = jdbc.query("""
                select a.id, a.help_category_id, c.category_name, a.title, a.summary,
                       a.body_markdown, a.content_status, a.version_number, a.published_at_utc
                from help_article a join help_category c on c.id = a.help_category_id
                where a.id = ? and a.content_status = 'PUBLISHED'
                """, rs -> rs.next() ? helpArticle(rs) : null, articleId);
        if (article == null) throw new OrganizationService.OrganizationNotFound("Help article not found.");
        return article;
    }

    @Transactional
    public HelpArticleView createHelp(String title, Long categoryId, List<String> visibleRoleCodes,
            String summary, String content, String publicationStatus, Authentication actor) {
        if (!authorization.isOrganizationScoped(actor)
                || !authorization.hasPermission(actor, "HELP.MANAGE")) {
            throw new AccessDeniedException("Help management permission required.");
        }
        if (categoryId == null || visibleRoleCodes == null) {
            throw new OrganizationService.OrganizationValidationException(
                    "categoryId and visibleRoleCodes are required.");
        }
        if (jdbc.queryForObject("select count(*) from help_category where id = ?", Integer.class,
                categoryId) == 0) throw new OrganizationService.OrganizationNotFound("Help category not found.");
        validatePublicationStatus(publicationStatus);
        UserAccount account = account(actor);
        LocalDateTime now = utcNow();
        String code = "article-" + java.util.UUID.randomUUID();
        jdbc.update("""
                insert into help_article
                    (help_category_id, article_code, version_number, title, summary, body_markdown,
                     content_status, published_at_utc, authored_by_user_account_id,
                     created_at_utc, updated_at_utc)
                values (?, ?, 1, ?, ?, ?, ?, ?, ?, ?, ?)
                """, categoryId, code, title, summary, content,
                publicationStatus == null ? "DRAFT" : publicationStatus,
                "PUBLISHED".equals(publicationStatus) ? now : null, account.getId(), now, now);
        long id = jdbc.queryForObject("select last_insert_id()", Long.class);
        applyRoleVisibility(id, visibleRoleCodes);
        appendAudit(actor, "HELP_ARTICLE_CREATED", "HELP_ARTICLE", id, "title=" + title);
        return getHelpInternal(id);
    }

    @Transactional
    public HelpArticleView updateHelp(long articleId, String title, Long categoryId,
            List<String> visibleRoleCodes, String summary, String content, String publicationStatus,
            Authentication actor) {
        if (!authorization.isOrganizationScoped(actor)
                || !authorization.hasPermission(actor, "HELP.MANAGE")) {
            throw new AccessDeniedException("Help management permission required.");
        }
        if (categoryId == null || jdbc.queryForObject(
                "select count(*) from help_category where id = ?", Integer.class, categoryId) == 0) {
            throw new OrganizationService.OrganizationNotFound("Help category not found.");
        }
        if (visibleRoleCodes == null) throw new OrganizationService.OrganizationValidationException(
                "visibleRoleCodes is required.");
        validatePublicationStatus(publicationStatus);
        Integer priorVersion = jdbc.queryForObject(
                "select version_number from help_article where id = ?", Integer.class, articleId);
        if (priorVersion == null) throw new OrganizationService.OrganizationNotFound("Help article not found.");
        String code = jdbc.queryForObject("select article_code from help_article where id = ?",
                String.class, articleId);
        UserAccount account = account(actor);
        LocalDateTime now = utcNow();
        jdbc.update("""
                insert into help_article
                    (help_category_id, article_code, version_number, title, summary, body_markdown,
                     content_status, published_at_utc, authored_by_user_account_id,
                     created_at_utc, updated_at_utc)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, categoryId, code, priorVersion + 1, title, summary, content,
                publicationStatus == null ? "DRAFT" : publicationStatus,
                "PUBLISHED".equals(publicationStatus) ? now : null, account.getId(), now, now);
        long newId = jdbc.queryForObject("select last_insert_id()", Long.class);
        applyRoleVisibility(newId, visibleRoleCodes);
        appendAudit(actor, "HELP_ARTICLE_UPDATED", "HELP_ARTICLE", newId,
                "sourceArticleId=" + articleId);
        return getHelpInternal(newId);
    }

    private void applyRoleVisibility(long articleId, List<String> roleCodes) {
        jdbc.update("delete from help_article_role where help_article_id = ?", articleId);
        for (String roleCode : roleCodes == null ? List.<String>of() : roleCodes) {
            List<Integer> roleIds = jdbc.queryForList(
                    "select id from app_role where role_code = ?", Integer.class, roleCode);
            if (roleIds.isEmpty()) throw new OrganizationService.OrganizationValidationException(
                    "Unknown visible role code: " + roleCode);
            Integer roleId = roleIds.getFirst();
            jdbc.update("""
                        insert into help_article_role
                            (help_article_id, role_id, created_at_utc)
                        values (?, ?, ?)
                        on duplicate key update role_id = values(role_id)
                        """, articleId, roleId, utcNow());
        }
    }

    private static void validatePublicationStatus(String status) {
        if (status != null && !List.of("DRAFT", "PUBLISHED", "RETIRED").contains(status)) {
            throw new OrganizationService.OrganizationValidationException(
                    "Unsupported help article publication status.");
        }
    }

    private HelpArticleView getHelpInternal(long id) {
        HelpArticleView article = jdbc.query("""
                select a.id, a.help_category_id, c.category_name, a.title, a.summary,
                       a.body_markdown, a.content_status, a.version_number, a.published_at_utc
                from help_article a join help_category c on c.id = a.help_category_id
                where a.id = ?
                """, rs -> rs.next() ? helpArticle(rs) : null, id);
        if (article == null) throw new OrganizationService.OrganizationNotFound("Help article not found.");
        List<String> roles = jdbc.queryForList("""
                select ar.role_code from help_article_role har
                join app_role ar on ar.id = har.role_id where har.help_article_id = ?
                """, String.class, id);
        return article.withRoles(roles);
    }

    private HelpArticleView helpArticle(java.sql.ResultSet rs) throws java.sql.SQLException {
        Long published = rs.getTimestamp("published_at_utc") == null ? null
                : rs.getTimestamp("published_at_utc").getTime();
        return new HelpArticleView(rs.getLong("id"), rs.getLong("help_category_id"),
                rs.getString("category_name"), rs.getString("title"), rs.getString("summary"),
                rs.getString("body_markdown"), rs.getString("content_status"),
                rs.getInt("version_number"), published == null ? null :
                java.time.Instant.ofEpochMilli(published).toString(), List.of());
    }

    private static Object[] paramsForArticle(List<String> roles, Long categoryId, String search,
            int pageSize, int offset) {
        List<Object> values = new ArrayList<>(roles);
        values.add(categoryId);
        values.add(categoryId);
        values.add(search);
        values.add(search);
        values.add(search);
        values.add(pageSize);
        values.add(offset);
        return values.toArray();
    }

    private static Object[] paramsForCount(List<String> roles, Long categoryId, String search) {
        List<Object> values = new ArrayList<>(roles);
        values.add(categoryId);
        values.add(categoryId);
        values.add(search);
        values.add(search);
        values.add(search);
        return values.toArray();
    }

    private static String placeholders(int count) {
        return String.join(",", java.util.Collections.nCopies(count, "?"));
    }

    private UserAccount account(Authentication authentication) {
        return accounts.findByUsernameIgnoreCase(authentication.getName())
                .orElseThrow(() -> new OrganizationService.OrganizationNotFound(
                        "Authenticated account not found."));
    }

    private LocalDateTime utcNow() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    private void appendAudit(Authentication actor, String action, String type, Long targetId,
            String reference) {
        Long actorId = account(actor).getId();
        LocalDateTime now = utcNow();
        audit.append(actorId, "USER", action, type, targetId, now, reference,
                null, null, null, "HELP", now);
    }

    public record OnboardingView(List<WalkthroughProgress> walkthroughs) { }
    public record WalkthroughProgress(long walkthroughId, String roleCode, String title,
            String description, int versionNumber, int currentStep, String status,
            List<WalkthroughStepView> steps) { }
    public record WalkthroughStepView(int stepNumber, String title, String instructionText,
            String contextKey) { }
    public record HelpCategoryView(long id, String code, String name, int displayOrder) { }
    public record HelpArticleView(long id, long categoryId, String categoryName, String title,
            String summary, String content, String publicationStatus, int versionNumber,
            String publishedAtUtc, List<String> visibleRoleCodes) {
        HelpArticleView withRoles(List<String> roles) {
            return new HelpArticleView(id, categoryId, categoryName, title, summary, content,
                    publicationStatus, versionNumber, publishedAtUtc, roles);
        }
    }
    public record HelpArticleList(List<HelpArticleView> items,
            List<HelpCategoryView> categories, PageMeta page) { }
    public record PageMeta(int number, int size, long totalElements, int totalPages) { }
}
