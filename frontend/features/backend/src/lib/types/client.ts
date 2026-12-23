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

/**
 * [update-client]
 *
 * PATCH /clients/:id. Admin and marketer; only admins may change `nameMatchMode`.
 */
export const updateClientSchema = z.object({
  id: z.string().uuid(),
  name: z.string().trim().min(1).optional(),
  industry: z.string().trim().optional(),
  active: z.boolean().optional(),
  nameMatchMode: z.enum(['BLOCK', 'WARN']).optional(),
});
export type UpdateClientRequest = z.infer<typeof updateClientSchema>;
export type UpdateClientResponse = Client;
