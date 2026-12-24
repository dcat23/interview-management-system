'use server';

import {
  getQuestions,
  exportQuestionsByClient,
  exportQuestionsByTopic,
  getQuestionById,
  getSessionQuestions,
  linkQuestion,
  reorderSessionQuestions,
  unlinkQuestion,
} from './question';
import {
  type GetQuestionsRequest,
  type LinkQuestionRequest,
  type ReorderSessionQuestionsRequest,
  type UnlinkQuestionRequest,
} from '../types/question';

/**
 * [get-questions]
 * next-feature@0.2.4
 */
export async function getQuestionsAction(options?: GetQuestionsRequest) {
  return getQuestions(options);
}

/**
 * [export-questions-by-client]
 * next-feature@0.2.4
 */
export async function exportQuestionsByClientAction(clientId?: string) {
  return exportQuestionsByClient(clientId);
}

/**
 * [export-questions-by-topic]
 * next-feature@0.2.4
 */
export async function exportQuestionsByTopicAction(clientId?: string) {
  return exportQuestionsByTopic(clientId);
}

/**
 * [get-question-by-id]
 * next-feature@0.2.4
 */
export async function getQuestionByIdAction(id: string) {
  return getQuestionById(id);
}

/**
 * [get-session-questions]
 * next-feature@0.2.4
 */
export async function getSessionQuestionsAction(sessionId: string) {
  return getSessionQuestions(sessionId);
}

/**
 * [link-question]
 * next-feature@0.2.4
 */
export async function linkQuestionAction(
  sessionId: string,
  options: LinkQuestionRequest,
) {
  return linkQuestion(sessionId, options);
}

/**
 * [unlink-question]
 * next-feature@0.2.4
 */
export async function unlinkQuestionAction(options: UnlinkQuestionRequest) {
  return unlinkQuestion(options);
}

/**
 * [reorder-session-questions]
 * next-feature@0.2.4
 */
export async function reorderSessionQuestionsAction(
  sessionId: string,
  options: ReorderSessionQuestionsRequest,
) {
  return reorderSessionQuestions(sessionId, options);
}
