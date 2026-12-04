'use server';

import { updateMe } from './me';
import { type UpdateMeRequest } from '../types/me';

/**
 * [update-me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:15 pm
 */
export async function updateMeAction(options?: UpdateMeRequest) {
  return updateMe(options);
}
