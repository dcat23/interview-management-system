'use server';

import {
  applyBulkProposals,
  approveProposal,
  checkBulkProposals,
  checkProposal,
  createProposal,
  getProposals,
  getSessionProposals,
  rejectProposal,
} from './proposal';
import type {
  ApplyBulkProposalsRequest,
  ApproveProposalRequest,
  CheckBulkProposalsRequest,
  CheckProposalRequest,
  CreateProposalRequest,
  GetProposalsRequest,
  RejectProposalRequest,
} from '../types/proposal';

export async function checkProposalAction(options: CheckProposalRequest) {
  return checkProposal(options);
}

export async function createProposalAction(options: CreateProposalRequest) {
  return createProposal(options);
}

export async function getProposalsAction(options?: GetProposalsRequest) {
  return getProposals(options);
}

export async function getSessionProposalsAction(sessionId: string) {
  return getSessionProposals(sessionId);
}

export async function approveProposalAction(options: ApproveProposalRequest) {
  return approveProposal(options);
}

export async function rejectProposalAction(options: RejectProposalRequest) {
  return rejectProposal(options);
}

export async function checkBulkProposalsAction(options: CheckBulkProposalsRequest) {
  return checkBulkProposals(options);
}

export async function applyBulkProposalsAction(options: ApplyBulkProposalsRequest) {
  return applyBulkProposals(options);
}
