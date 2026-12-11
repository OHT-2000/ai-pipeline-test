export type Role = 'USER' | 'MODERATOR' | 'ADMIN';

export interface SessionUser {
  id: string;
  displayName: string;
  roles: Role[];
}

export interface Session {
  user: SessionUser;
  accessToken: string;
}

/**
 * Access tokens live in memory only (ADR-004). The refresh token is an HttpOnly cookie the
 * client never reads.
 */
let accessToken: string | null = null;

export const tokenStore = {
  get(): string | null {
    return accessToken;
  },
  set(value: string | null): void {
    accessToken = value;
  },
};

export function hasRole(session: Session | null, role: Role): boolean {
  return session?.user.roles.includes(role) ?? false;
}

export function isStaff(session: Session | null): boolean {
  return hasRole(session, 'MODERATOR') || hasRole(session, 'ADMIN');
}
