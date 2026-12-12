package com.marketplace.banner.application;

import com.marketplace.banner.infrastructure.JdbcAdminCategoryRepository;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.FieldViolation;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-1105: the category list is administered, and a category in use cannot vanish. */
@Service
public class CategoryAdminService {

    private final JdbcAdminCategoryRepository repo;

    public CategoryAdminService(JdbcAdminCategoryRepository repo) {
        this.repo = repo;
    }

    public List<BannerViews.CategoryView> list() {
        return repo.list();
    }

    @Transactional
    public Result<BannerViews.CategoryView> create(String slug, String name, Integer sortOrder) {
        if (slug == null || !slug.matches("[a-z0-9-]{2,60}")) {
            return Result.err(DomainError.validation("The slug must be lower-case letters, digits or dashes",
                    List.of(new FieldViolation("slug", "invalid"))));
        }
        if (name == null || name.isBlank()) {
            return Result.err(DomainError.validation("A name is required", List.of(new FieldViolation("name", "invalid"))));
        }
        if (repo.slugExists(slug)) {
            return Result.err(DomainError.validation("That slug is taken",
                    List.of(new FieldViolation("slug", "already taken"))));
        }
        UUID id = repo.insert(slug, name.trim(), sortOrder == null ? 0 : sortOrder);
        return Result.ok(repo.find(id).orElseThrow());
    }

    @Transactional
    public Result<BannerViews.CategoryView> update(UUID id, String name, Integer sortOrder, Boolean active) {
        Optional<BannerViews.CategoryView> found = repo.find(id);
        if (found.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The category does not exist"));
        }
        if (name == null || name.isBlank()) {
            return Result.err(DomainError.validation("A name is required", List.of(new FieldViolation("name", "invalid"))));
        }
        BannerViews.CategoryView current = found.get();
        repo.update(id, name.trim(), sortOrder == null ? current.sortOrder() : sortOrder,
                active == null ? current.active() : active);
        return Result.ok(repo.find(id).orElseThrow());
    }

    @Transactional
    public Result<Boolean> delete(UUID id) {
        if (repo.find(id).isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The category does not exist"));
        }
        if (repo.usedByListings(id)) {
            return Result.err(DomainError.of(ErrorCodes.INVALID_STATE_TRANSITION,
                    "The category is still used by listings"));
        }
        repo.delete(id);
        return Result.ok(Boolean.TRUE);
    }
}
