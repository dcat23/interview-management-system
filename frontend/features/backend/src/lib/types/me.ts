import type { Role } from '@feature/base/server';
import { z } from 'zod';

/**
 * [me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:11 pm
 *
 * The signed-in user's profile (GET/PATCH /auth/me)
 */
export interface Me {
  id: string;
  name: string;
  email: string;
  roles: Role[];
  active: boolean;
  createdAt: string;
}

/**
 * [get-me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:11 pm
 */
export type GetMeResponse = Me;

/**
 * [update-me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:15 pm
 *
 * Partial update of the user's own name/email. Changing the email ends the
 * session: the access token's subject is the email.
 */
export const updateMeSchema = z.object({
  name: z.string().min(1).optional(),
  email: z.string().email().optional(),
});
export type UpdateMeRequest = z.infer<typeof updateMeSchema>;
export type UpdateMeResponse = Me;
