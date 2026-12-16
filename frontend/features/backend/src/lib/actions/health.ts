import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import { type GetHealthRequest, type GetHealthResponse } from '../types/health';

/**
 * Backend health from the Spring Boot actuator. The endpoint is public
 * (/actuator/health/** in the backend's jwt.security.public-paths), so this
 * works without a session. A DOWN backend answers 503, which comes back as
 * `success: false`.
 *
 * [get-health]
 * next-feature@0.2.4
 * December 15th 2026, 7:02:51 pm
 */
export const getHealth = withApi(async (options?: GetHealthRequest) => {
  const endpoint = '/actuator/health';

  const response = await api.get<GetHealthResponse>(endpoint, {
    timeout: options?.timeout,
  });
  return response;
}, {});
