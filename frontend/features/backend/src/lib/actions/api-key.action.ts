'use server';

import { createApiKey, revokeApiKey } from './api-key';
import {
  type CreateApiKeyRequest,
  type RevokeApiKeyRequest,
} from '../types/api-key';

/**
 * [create-api-key]
 * next-feature@0.2.4
 */
export async function createApiKeyAction(options: CreateApiKeyRequest) {
  return createApiKey(options);
}

/**
 * [revoke-api-key]
 * next-feature@0.2.4
 */
export async function revokeApiKeyAction(options: RevokeApiKeyRequest) {
  return revokeApiKey(options);
}
