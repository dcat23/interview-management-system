import type { Client, Page, Pageable } from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-clients]
 * next-feature@0.2.4
 */
export type GetClientsRequest = Pageable & {
  isActive?: boolean;
  search?: string;
  /** e.g. "name,asc" - see GET /clients in the API reference for sortable fields. */
  sort?: string;
};
export type GetClientsResponse = Page<Client>;

/**
 * [get-client-by-id]
 * next-feature@0.2.4
 */
export type GetClientByIdResponse = Client;

/**
 * [create-client]
 * next-feature@0.2.4
 *
 * POST /clients. Admin and marketer roles only.
 */
export const createClientSchema = z.object({
  name: z.string().trim().min(1),
  industry: z.string().trim().optional(),
});
export type CreateClientRequest = z.infer<typeof createClientSchema>;
export type CreateClientResponse = Client;
