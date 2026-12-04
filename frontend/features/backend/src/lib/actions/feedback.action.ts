'use server';

import { getFeedback, createFeedback, updateFeedback } from './feedback';
import {
  type CreateFeedbackRequest,
  type UpdateFeedbackRequest,
} from '../types/feedback';

/**
 * [get-feedback]
 * next-feature@0.2.4
 */
export async function getFeedbackAction(sessionId: string) {
  return getFeedback(sessionId);
}

/**
 * [create-feedback]
 * next-feature@0.2.4
 */
export async function createFeedbackAction(
  sessionId: string,
  options: CreateFeedbackRequest,
) {
  return createFeedback(sessionId, options);
}

/**
 * [update-feedback]
 * next-feature@0.2.4
 */
export async function updateFeedbackAction(
  sessionId: string,
  options: UpdateFeedbackRequest,
) {
  return updateFeedback(sessionId, options);
}
