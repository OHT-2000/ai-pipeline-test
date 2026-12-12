package com.marketplace.banner.infrastructure;

import com.marketplace.banner.application.BannerViews;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAdminCategoryRepository {

    private final JdbcTemplate jdbc;

    public JdbcAdminCategoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<BannerViews.CategoryView> list() {
        return jdbc.query("select id, slug, name, position, active from category order by position, name",
                (rs, rowNum) -> new BannerViews.CategoryView(rs.getObject("id", UUID.class),
                        rs.getString("slug"), rs.getString("name"), rs.getInt("position"),
                        rs.getBoolean("active")));
    }

    public boolean slugExists(String slug) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from category where slug = ?)",
                Boolean.class, slug));
    }

    public UUID insert(String slug, String name, int sortOrder) {
        return jdbc.queryForObject("""
                insert into category (slug, name, position) values (?, ?, ?) returning id
                """, UUID.class, slug, name, sortOrder);
    }

    public Optional<BannerViews.CategoryView> find(UUID id) {
        return jdbc.query("select id, slug, name, position, active from category where id = ?",
                (rs, rowNum) -> new BannerViews.CategoryView(rs.getObject("id", UUID.class),
                        rs.getString("slug"), rs.getString("name"), rs.getInt("position"),
                        rs.getBoolean("active")), id).stream().findFirst();
    }

    public void update(UUID id, String name, int sortOrder, boolean active) {
        jdbc.update("update category set name = ?, position = ?, active = ? where id = ?",
                name, sortOrder, active, id);
    }

    public boolean usedByListings(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists(select 1 from listing where category_id = ?)", Boolean.class, id));
    }

    public void delete(UUID id) {
        jdbc.update("delete from category where id = ?", id);
    }
}
