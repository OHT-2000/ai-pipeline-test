package com.marketplace.access.infrastructure;

import com.marketplace.access.application.RoleRepository;
import com.marketplace.access.application.UserSummary;
import com.marketplace.identity.domain.AccountStatus;
import com.marketplace.identity.domain.Role;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RoleRepositoryAdapter implements RoleRepository {

    private final JdbcTemplate jdbc;

    public RoleRepositoryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<Role> rolesOf(UUID userId) {
        List<String> values = jdbc.queryForList("select role from user_role where user_id = ?", String.class, userId);
        Set<Role> roles = EnumSet.noneOf(Role.class);
        values.forEach(value -> roles.add(Role.valueOf(value)));
        return roles;
    }

    @Override
    public void grant(UUID userId, Role role, UUID grantedBy) {
        jdbc.update("""
                insert into user_role (user_id, role, granted_by) values (?, ?, ?)
                on conflict (user_id, role) do nothing
                """, userId, role.name(), grantedBy);
    }

    @Override
    public void revoke(UUID userId, Role role) {
        jdbc.update("delete from user_role where user_id = ? and role = ?", userId, role.name());
    }

    @Override
    public long countActiveHolders(Role role) {
        Long count = jdbc.queryForObject("""
                select count(*) from user_role r
                join app_user u on u.id = r.user_id
                where r.role = ? and u.status = 'ACTIVE'
                """, Long.class, role.name());
        return count == null ? 0 : count;
    }

    @Override
    public List<UserSummary> search(String query, Role role, AccountStatus status, int offset, int limit) {
        Query built = build(query, role, status);
        built.args().add(limit);
        built.args().add(offset);
        return jdbc.query(built.sql() + " order by u.created_at desc limit ? offset ?", this::map, built.args().toArray());
    }

    @Override
    public long count(String query, Role role, AccountStatus status) {
        Query built = build(query, role, status);
        Long total = jdbc.queryForObject("select count(*) from (" + built.sql() + ") matched", Long.class,
                built.args().toArray());
        return total == null ? 0 : total;
    }

    private Query build(String query, Role role, AccountStatus status) {
        StringBuilder sql = new StringBuilder("""
                select u.id, u.email, u.display_name, u.status, u.created_at, u.last_login_at,
                       coalesce((select array_agg(r.role) from user_role r where r.user_id = u.id), '{}') as roles
                from app_user u
                where 1 = 1
                """);
        List<Object> args = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            sql.append(" and (u.email ilike ? or u.display_name ilike ?)");
            String pattern = "%" + query + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (role != null) {
            sql.append(" and exists (select 1 from user_role r where r.user_id = u.id and r.role = ?)");
            args.add(role.name());
        }
        if (status != null) {
            sql.append(" and u.status = ?");
            args.add(status.name());
        }
        return new Query(sql.toString(), args);
    }

    private UserSummary map(ResultSet rs, int rowNum) throws SQLException {
        Set<Role> roles = EnumSet.of(Role.USER);
        Array array = rs.getArray("roles");
        if (array != null) {
            Arrays.stream((Object[]) array.getArray()).map(Object::toString).map(Role::valueOf).forEach(roles::add);
        }
        java.sql.Timestamp lastLogin = rs.getTimestamp("last_login_at");
        return new UserSummary(rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("display_name"),
                roles, AccountStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                lastLogin == null ? null : lastLogin.toInstant());
    }

    private record Query(String sql, List<Object> args) {
    }
}
