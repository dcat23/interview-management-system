'use server';

import { createOAuthClient, deleteOAuthClient } from './oauth-client';
import {
  type CreateOAuthClientRequest,
  type DeleteOAuthClientRequest,
} from '../types/oauth-client';

/**
 * [create-oauth-client]
 */
export async function createOAuthClientAction(options: CreateOAuthClientRequest) {
  return createOAuthClient(options);
}

/**
 * [delete-oauth-client]
 */
export async function deleteOAuthClientAction(options: DeleteOAuthClientRequest) {
  return deleteOAuthClient(options);
}
