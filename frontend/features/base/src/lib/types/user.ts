/**
 * [role]
 * next-feature@0.1.4-0
 * July 25th 2026, 3:12:36 am
 * 
 * Matches AuthService#login on the backend, which lowercases the Spring
 * but the wire value is not — see AuthService.java: .toLowerCase()).
 * Security authority before returning it (UserRole enum is uppercase,
 */
export type Role = 'candidate' | 'marketer' | 'supporter' | 'admin' | 'reviewer';

/**
 * A user can hold several roles; the app shows one role's pages at a time
 * (the session's `role`). Without a choice, the first role here that the
 * user holds is shown.
 */
export const ROLE_PRIORITY: readonly Role[] = ['admin', 'marketer', 'supporter', 'reviewer', 'candidate'];

/** The role view to show when the user hasn't picked one. */
export function defaultRole(roles: readonly Role[]): Role | undefined {
  return ROLE_PRIORITY.find((role) => roles.includes(role));
}

/**
 * Matches CandidateResponse on the backend (user/dto/CandidateResponse.java)
 * — a minimal, name-only projection of a CANDIDATE-role user, distinct from
 * the admin-only User type.
 */
export interface Candidate {
  id: string;
  name: string;
}


/**
 * Wire value of the backend UserRole enum on /users endpoints. Unlike /auth
 * (see Role above), UserResponse serializes the enum as-is — uppercase.
 */
export type UserRole = 'CANDIDATE' | 'MARKETER' | 'SUPPORTER' | 'ADMIN' | 'REVIEWER';

export const USER_ROLES: readonly UserRole[] = ['CANDIDATE', 'MARKETER', 'SUPPORTER', 'ADMIN', 'REVIEWER'];

/** CANDIDATE is never combined with another role (the backend refuses it). */
export const EXCLUSIVE_ROLE: UserRole = 'CANDIDATE';

/**
 * Matches UserResponse on the backend (user/dto/UserResponse.java) — the
 * full, admin-only view of a user returned by /users.
 */
export interface User {
  id: string;
  name: string;
  email: string;
  /** At least one, in the backend's enum order */
  roles: UserRole[];
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

/**
 * Matches UserLookupResponse on the backend (user/dto/UserLookupResponse.java)
 * — the minimal id/name/roles projection returned by GET /users/lookup.
 */
export interface UserLookup {
  id: string;
  name: string;
  roles: UserRole[];
}
