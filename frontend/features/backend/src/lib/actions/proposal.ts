import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import type { z } from 'zod';
import api from '../config/client';
import {
  applyBulkProposalsSchema,
  approveProposalSchema,
  checkBulkProposalsSchema,
  checkProposalSchema,
  createProposalSchema,
  rejectProposalSchema,
  type ApplyBulkProposalsRequest,
  type ApplyBulkProposalsResponse,
  type ApproveProposalRequest,
  type ApproveProposalResponse,
  type CheckBulkProposalsRequest,
  type CheckBulkProposalsResponse,
  type CheckProposalRequest,
  type CheckProposalResponse,
  type CreateProposalRequest,
  type CreateProposalResponse,
  type GetProposalsRequest,
  type GetProposalsResponse,
  type GetSessionProposalsResponse,
  type RejectProposalRequest,
  type RejectProposalResponse,
} from '../types/proposal';

function parse<T>(schema: z.ZodType<T>, value: unknown): T {
  const parsed = schema.safeParse(value);
  if (!parsed.success) {
    throw parsed.error;
  }
  return parsed.data;
}

/** [check-question-proposal] */
export const checkProposal = withApi(async (options: CheckProposalRequest) => {
  return api.post<CheckProposalResponse>('/question-proposals/check', parse(checkProposalSchema, options));
}, {});

/** [create-question-proposal] */
export const createProposal = withApi(async (options: CreateProposalRequest) => {
  return api.post<CreateProposalResponse>('/question-proposals', parse(createProposalSchema, options));
}, {});

/** [get-question-proposals] */
export const getProposals = withApi(
  async (options?: GetProposalsRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetProposalsResponse>('/question-proposals?' + params.toString());
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/** [get-session-question-proposals] */
export const getSessionProposals = withApi(
  async (sessionId: string) => {
    return api.get<GetSessionProposalsResponse>(`/sessions/${sessionId}/question-proposals`);
  },
  { fallbackData: [] },
);

/** [approve-question-proposal] */
export const approveProposal = withApi(async (options: ApproveProposalRequest) => {
  const { id, ...body } = parse(approveProposalSchema, options);
  return api.post<ApproveProposalResponse>(`/question-proposals/${id}/approve`, body);
}, {});

/** [reject-question-proposal] */
export const rejectProposal = withApi(async (options: RejectProposalRequest) => {
  const { id, ...body } = parse(rejectProposalSchema, options);
  return api.post<RejectProposalResponse>(`/question-proposals/${id}/reject`, body);
}, {});

/** [check-bulk-question-proposals] */
export const checkBulkProposals = withApi(async (options: CheckBulkProposalsRequest) => {
  return api.post<CheckBulkProposalsResponse>('/question-proposals/bulk/check', parse(checkBulkProposalsSchema, options));
}, {});

/** [apply-bulk-question-proposals] */
export const applyBulkProposals = withApi(async (options: ApplyBulkProposalsRequest) => {
  return api.post<ApplyBulkProposalsResponse>('/question-proposals/bulk', parse(applyBulkProposalsSchema, options));
}, {});
