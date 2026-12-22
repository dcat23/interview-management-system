'use server';

import { ApiError, type ApiResponse } from '@next-feature/client';
import { redirect } from 'next/navigation';
import { auth, signIn, signOut, updateSession } from '../auth';
import { ROLE_HOME, type Role } from '../constants/roles';
import { loginSchema, type LoginRequest } from '../types/auth';

/**
 * Sign-in form action (useActionState). Returns the submitted values in
 * every branch so the form keeps what the user typed. Rejected credentials
 * come back as a failed response, without saying why.
 */
export async function loginFormAction(
  prevState: ApiResponse<LoginRequest>,
  formData: FormData,
): Promise<ApiResponse<LoginRequest>> {
  const data: LoginRequest = {
    email: String(formData.get('email') ?? ''),
    password: String(formData.get('password') ?? ''),
  };

  const parsed = loginSchema.safeParse(data);
  if (!parsed.success) {
    const error = ApiError.of(parsed.error);
    return { success: false, error: error.body, message: error.message, data };
  }

  try {
    await signIn('credentials', { redirect: false, ...parsed.data });
  } catch {
    // authorize() returned null (bad credentials) or the backend failed
    const detail = 'Invalid email or password';
    return {
      success: false,
      error: {
        type: 'about:blank',
        title: 'Unauthorized',
        status: 401,
        detail,
      },
      message: detail,
      data,
    };
  }

  return { success: true, message: 'Signed in successfully', data };
}

/**
 * Sign-out <form action>. The signOut event (auth.config.ts) revokes the
 * backend tokens. signOut() redirects by throwing, so it must not run
 * inside a try/catch.
 */
export async function signOutAction(): Promise<void> {
  await signOut({ redirectTo: '/login' });
}

/**
 * Shows another of the user's roles: its pages and navigation. Only a role
 * the user holds is accepted (checked again in the jwt callback). Roles an
 * admin grants later appear at the next sign-in.
 */
export async function switchRoleAction(role: Role): Promise<void> {
  const session = await auth();
  if (!session?.user?.roles?.includes(role)) return;
  await updateSession({ user: { role } });
  redirect(ROLE_HOME[role]);
}
