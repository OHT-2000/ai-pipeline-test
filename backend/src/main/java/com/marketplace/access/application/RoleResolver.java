package com.marketplace.access.application;

import com.marketplace.identity.domain.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * RULE-401: effective roles are resolved per request with a 60 second cache, and the cache is
 * invalidated on every write so a grant takes effect immediately (AC-031).
 */
@Service
public class RoleResolver {

    private static final Duration TTL = Duration.ofSeconds(60);

    private final RoleRepository roles;
    private final Clock clock;
    private final Map<UUID, Entry> cache = new ConcurrentHashMap<>();

    public RoleResolver(RoleRepository roles, Clock clock) {
        this.roles = roles;
        this.clock = clock;
    }

    public Set<Role> effectiveRoles(UUID userId) {
        Instant now = clock.instant();
        Entry entry = cache.get(userId);
        if (entry != null && entry.expiresAt().isAfter(now)) {
            return entry.roles();
        }
        Set<Role> resolved = EnumSet.of(Role.USER);
        resolved.addAll(roles.rolesOf(userId));
        cache.put(userId, new Entry(resolved, now.plus(TTL)));
        return resolved;
    }

    public void invalidate(UUID userId) {
        cache.remove(userId);
    }

    private record Entry(Set<Role> roles, Instant expiresAt) {
    }
}
