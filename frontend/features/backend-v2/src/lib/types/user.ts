import type {
  Page,
  Pageable,
  User,
  UserLookup,
  UserRole,
} from '@feature/base/server';
import { z } from 'zod';

const userRoleSchema = z.enum(['CANDIDATE', 'MARKETER', 'SUPPORTER', 'ADMIN']);

/**
 * [get-users]
 * next-feature@0.2.4
 *
 * GET /users. Admin only. The backend treats a missing isActive as true, so
 * inactive users only come back when isActive=false is passed explicitly.
 */
export type GetUsersRequest = Pageable & {
  role?: UserRole;
  isActive?: boolean;
};
export type GetUsersResponse = Page<User>;

/**
 * [create-user]
 * next-feature@0.2.4
 *
 * POST /users. Admin only. 409 when the email is already in use.
 */
export const createUserSchema = z.object({
  name: z.string().trim().min(1),
  email: z.string().trim().email(),
  password: z.string().min(12),
  role: userRoleSchema,
});
export type CreateUserRequest = z.infer<typeof createUserSchema>;
export type CreateUserResponse = User;

/**
 * [update-user]
 * next-feature@0.2.4
 *
 * PATCH /users/:id. Admin only. Partial — omitted fields are left unchanged.
 * 409 when the new email is already in use.
 */
export const updateUserSchema = z.object({
  id: z.string().uuid(),
  name: z.string().trim().min(1).optional(),
  email: z.string().trim().email().optional(),
  role: userRoleSchema.optional(),
  active: z.boolean().optional(),
});
export type UpdateUserRequest = z.infer<typeof updateUserSchema>;
export type UpdateUserResponse = User;

/**
 * [lookup-users]
 * next-feature@0.2.4
 *
 * GET /users/lookup. Case-insensitive partial name search, open to admin,
 * marketer, and supporter (unlike the admin-only GET /users). Capped at 20.
 */
export type LookupUsersRequest = {
  query: string;
  role?: UserRole;
};
export type LookupUsersResponse = UserLookup[];
