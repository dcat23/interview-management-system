import type { Role } from '@feature/base/server';

export type { Role };

/**
 * [role-home]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:36 pm
 *
 * Each role's section: the proxy sends signed-in users here and keeps them
 * out of other roles' sections.
 */
export const ROLE_HOME: Record<Role, string> = {
  candidate: '/candidate',
  marketer: '/marketer',
  supporter: '/supporter',
  admin: '/admin',
  reviewer: '/reviewer',
};
