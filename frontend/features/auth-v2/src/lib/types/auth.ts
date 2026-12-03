import { z } from 'zod';

/**
 * What the sign-in form posts. authorize() validates it again before
 * login() (lib/auth/backend.ts).
 */
export const loginSchema = z.object({
  email: z.string().email(),
  password: z.string().min(1),
});
export type LoginRequest = z.infer<typeof loginSchema>;
