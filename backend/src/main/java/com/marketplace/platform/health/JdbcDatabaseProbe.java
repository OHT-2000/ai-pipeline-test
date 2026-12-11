package com.marketplace.platform.health;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcDatabaseProbe implements DatabaseProbe {

    private final JdbcTemplate jdbcTemplate;

    public JdbcDatabaseProbe(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean isAvailable() {
        Integer result = jdbcTemplate.queryForObject("select 1", Integer.class);
        return result != null && result == 1;
    }
}
