import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  createUserSchema,
  updateUserSchema,
  type CreateUserRequest,
  type CreateUserResponse,
  type GetUsersRequest,
  type GetUsersResponse,
  type LookupUsersRequest,
  type LookupUsersResponse,
  type UpdateUserRequest,
  type UpdateUserResponse,
} from '../types/user';

/**
 * [get-users]
 * next-feature@0.2.4
 */
export const getUsers = withApi(
  async (options?: GetUsersRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetUsersResponse>('/users?' + params.toString());
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [create-user]
 * next-feature@0.2.4
 */
export const createUser = withApi(async (options: CreateUserRequest) => {
  const parsed = createUserSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateUserResponse>('/users', parsed.data);
}, {});

/**
 * [update-user]
 * next-feature@0.2.4
 */
export const updateUser = withApi(async (options: UpdateUserRequest) => {
  const parsed = updateUserSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  const { id, ...body } = parsed.data;
  return api.patch<UpdateUserResponse>(`/users/${id}`, body);
}, {});

/**
 * [lookup-users]
 * next-feature@0.2.4
 */
export const lookupUsers = withApi(
  async (options: LookupUsersRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<LookupUsersResponse>('/users/lookup?' + params.toString());
  },
  { fallbackData: [] },
);
