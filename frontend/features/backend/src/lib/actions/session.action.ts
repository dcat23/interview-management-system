'use server';

import {
  getInterviewSessions,
  transitionSessionStatus,
  createSession,
  rescheduleSession,
  lookupSessionModes,
  lookupSessionRounds,
  updateSession,
} from './session';
import {
  type CreateSessionRequest,
  type GetInterviewSessionsRequest,
  type RescheduleSessionRequest,
  type TransitionSessionStatusRequest,
  type UpdateSessionRequest,
} from '../types/session';

/**
 * [get-interview-sessions]
 * next-feature@0.2.4
 */
export async function getInterviewSessionsAction(
  options?: GetInterviewSessionsRequest,
) {
  return getInterviewSessions(options);
}

/**
 * [transition-session-status]
 * next-feature@0.2.4
 */
export async function transitionSessionStatusAction(
  sessionId: string,
  options: TransitionSessionStatusRequest,
) {
  return transitionSessionStatus(sessionId, options);
}

/**
 * [create-session]
 * next-feature@0.2.4
 */
export async function createSessionAction(
  processId: string,
  options: CreateSessionRequest,
) {
  return createSession(processId, options);
}

/**
 * [reschedule-session]
 * next-feature@0.2.4
 */
export async function rescheduleSessionAction(
  sessionId: string,
  options: RescheduleSessionRequest,
) {
  return rescheduleSession(sessionId, options);
}

/**
 * [lookup-session-modes]
 * next-feature@0.2.4
 */
export async function lookupSessionModesAction(query?: string) {
  return lookupSessionModes(query);
}

/**
 * [lookup-session-rounds]
 * next-feature@0.2.4
 */
export async function lookupSessionRoundsAction(query?: string) {
  return lookupSessionRounds(query);
}

/**
 * [update-session]
 * next-feature@0.2.4
 */
export async function updateSessionAction(
  sessionId: string,
  options: UpdateSessionRequest,
) {
  return updateSession(sessionId, options);
}
