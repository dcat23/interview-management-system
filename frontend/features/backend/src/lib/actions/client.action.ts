'use server';

import { getClients, createClient, updateClient } from './client';
import {
  type CreateClientRequest,
  type GetClientsRequest,
  type UpdateClientRequest,
} from '../types/client';

/**
 * [get-clients]
 * next-feature@0.2.4
 */
export async function getClientsAction(options?: GetClientsRequest) {
  return getClients(options);
}

/**
 * [create-client]
 * next-feature@0.2.4
 */
export async function createClientAction(options: CreateClientRequest) {
  return createClient(options);
}

/**
 * [update-client]
 */
export async function updateClientAction(options: UpdateClientRequest) {
  return updateClient(options);
}
