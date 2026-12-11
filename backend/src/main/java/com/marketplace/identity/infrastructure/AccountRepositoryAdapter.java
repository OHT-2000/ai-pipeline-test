package com.marketplace.identity.infrastructure;

import com.marketplace.identity.application.AccountRepository;
import com.marketplace.identity.application.DuplicateEmailException;
import com.marketplace.identity.domain.Account;
import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepositoryAdapter implements AccountRepository {

    private static final String SELECT = """
            select u.*, coalesce((select array_agg(r.role) from user_role r where r.user_id = u.id), '{}') as roles
            from app_user u
            """;

    private final JdbcTemplate jdbc;

    public AccountRepositoryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Account> findByEmail(String email) {
        return jdbc.query(SELECT + " where u.email = ?", mapper(), email).stream().findFirst();
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return jdbc.query(SELECT + " where u.id = ?", mapper(), id).stream().findFirst();
    }

    @Override
    public Account insert(NewAccount account) {
        try {
            return jdbc.query("""
                    insert into app_user (email, password_hash, display_name, phone_e164, city)
                    values (?, ?, ?, ?, ?)
                    returning id, email, password_hash, display_name, phone_e164, city, contact_sharing_enabled,
                              status, created_at, updated_at
                    """,
                    (rs, rowNum) -> map(rs, EnumSet.of(Role.USER)),
                    account.email(), account.passwordHash(), account.displayName(), account.phone(),
                    account.city()).get(0);
        } catch (DuplicateKeyException race) {
            throw new DuplicateEmailException(account.email(), race);
        }
    }

    @Override
    public void updateProfile(UUID id, String displayName, String phone, String city, boolean contactSharing,
                              Instant at) {
        jdbc.update("""
                update app_user
                set display_name = ?, phone_e164 = ?, city = ?, contact_sharing_enabled = ?,
                    contact_sharing_updated_at = case when contact_sharing_enabled <> ? then ? else contact_sharing_updated_at end,
                    updated_at = ?, version = version + 1
                where id = ?
                """, displayName, phone, city, contactSharing, contactSharing, java.sql.Timestamp.from(at),
                java.sql.Timestamp.from(at), id);
    }

    @Override
    public void updatePassword(UUID id, String passwordHash, Instant at) {
        jdbc.update("update app_user set password_hash = ?, updated_at = ?, version = version + 1 where id = ?",
                passwordHash, java.sql.Timestamp.from(at), id);
    }

    @Override
    public void recordSuccessfulLogin(UUID id, Instant at) {
        jdbc.update("update app_user set last_login_at = ? where id = ?", java.sql.Timestamp.from(at), id);
    }

    private RowMapper<Account> mapper() {
        return (rs, rowNum) -> map(rs, roles(rs));
    }

    private Account map(ResultSet rs, Set<Role> roles) throws SQLException {
        return new Account(
                rs.getObject("id", UUID.class),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getString("display_name"),
                rs.getString("phone_e164"),
                rs.getString("city"),
                rs.getBoolean("contact_sharing_enabled"),
                AccountStatus.valueOf(rs.getString("status")),
                roles,
                instant(rs, "created_at"),
                instant(rs, "updated_at"));
    }

    private Set<Role> roles(ResultSet rs) throws SQLException {
        java.sql.Array array = rs.getArray("roles");
        Set<Role> roles = EnumSet.of(Role.USER);
        if (array != null) {
            Arrays.stream((Object[]) array.getArray()).map(Object::toString).map(Role::valueOf).forEach(roles::add);
        }
        return roles;
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        java.sql.Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
