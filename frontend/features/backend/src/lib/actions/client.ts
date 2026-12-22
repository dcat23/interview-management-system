import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  createClientSchema,
  updateClientSchema,
  type CreateClientRequest,
  type CreateClientResponse,
  type GetClientByIdResponse,
  type GetClientsRequest,
  type GetClientsResponse,
  type UpdateClientRequest,
  type UpdateClientResponse,
} from '../types/client';

/**
 * [get-clients]
 * next-feature@0.2.4
 */
export const getClients = withApi(
  async (options?: GetClientsRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetClientsResponse>('/clients?' + params.toString());
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [get-client-by-id]
 * next-feature@0.2.4
 */
export const getClientById = withApi(async (id: string) => {
  return api.get<GetClientByIdResponse>(`/clients/${id}`);
}, {});

/**
 * [create-client]
 * next-feature@0.2.4
 */
export const createClient = withApi(async (options: CreateClientRequest) => {
  const parsed = createClientSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateClientResponse>('/clients', parsed.data);
}, {});

/**
 * [update-client]
 */
export const updateClient = withApi(async (options: UpdateClientRequest) => {
  const parsed = updateClientSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  const { id, ...body } = parsed.data;
  return api.patch<UpdateClientResponse>(`/clients/${id}`, body);
}, {});
