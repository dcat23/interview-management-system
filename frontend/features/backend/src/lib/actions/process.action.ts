'use server';

import {
  getInterviewProcesses,
  createProcess,
  lookupProcessTechnologies,
  updateProcess,
} from './process';
import {
  type CreateProcessRequest,
  type GetInterviewProcessesRequest,
  type UpdateProcessRequest,
} from '../types/process';

/**
 * [get-interview-processes]
 * next-feature@0.2.4
 */
export async function getInterviewProcessesAction(
  options?: GetInterviewProcessesRequest,
) {
  return getInterviewProcesses(options);
}

/**
 * [create-process]
 * next-feature@0.2.4
 */
export async function createProcessAction(options: CreateProcessRequest) {
  return createProcess(options);
}

/**
 * [lookup-process-technologies]
 * next-feature@0.2.4
 */
export async function lookupProcessTechnologiesAction(query?: string) {
  return lookupProcessTechnologies(query);
}

/**
 * [update-process]
 * next-feature@0.2.4
 */
export async function updateProcessAction(
  processId: string,
  options: UpdateProcessRequest,
) {
  return updateProcess(processId, options);
}
