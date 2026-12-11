package com.marketplace.selling.infrastructure;

import com.marketplace.selling.application.Category;
import com.marketplace.selling.application.CategoryRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCategoryRepository implements CategoryRepository {

    private final JdbcTemplate jdbc;

    public JdbcCategoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Category> findActive() {
        return jdbc.query("select id, slug, name from category where active order by position",
                (rs, rowNum) -> new Category(rs.getObject("id", UUID.class), rs.getString("slug"),
                        rs.getString("name")));
    }

    @Override
    public Optional<Category> findById(UUID id) {
        return jdbc.query("select id, slug, name from category where id = ?",
                (rs, rowNum) -> new Category(rs.getObject("id", UUID.class), rs.getString("slug"),
                        rs.getString("name")), id).stream().findFirst();
    }
}
