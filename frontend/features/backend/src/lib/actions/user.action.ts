'use server';

import { getUsers, createUser, updateUser, lookupUsers } from './user';
import {
  type CreateUserRequest,
  type GetUsersRequest,
  type LookupUsersRequest,
  type UpdateUserRequest,
} from '../types/user';

/**
 * [get-users]
 * next-feature@0.2.4
 */
export async function getUsersAction(options?: GetUsersRequest) {
  return getUsers(options);
}

/**
 * [create-user]
 * next-feature@0.2.4
 */
export async function createUserAction(options: CreateUserRequest) {
  return createUser(options);
}

/**
 * [update-user]
 * next-feature@0.2.4
 */
export async function updateUserAction(options: UpdateUserRequest) {
  return updateUser(options);
}

/**
 * [lookup-users]
 * next-feature@0.2.4
 */
export async function lookupUsersAction(options: LookupUsersRequest) {
  return lookupUsers(options);
}
