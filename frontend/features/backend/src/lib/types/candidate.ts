import type { Candidate, Page, Pageable } from '@feature/base/server';

/**
 * [get-candidates]
 * next-feature@0.2.4
 *
 * ids?: filter to a specific set of candidate ids for batch name resolution
 * (e.g. resolving candidateName across a page of processes/sessions in one call).
 */
export type GetCandidatesRequest = Pageable & {
  ids?: string[];
};
export type GetCandidatesResponse = Page<Candidate>;

/**
 * [get-candidate-by-id]
 * next-feature@0.2.4
 */
export type GetCandidateByIdResponse = Candidate;
