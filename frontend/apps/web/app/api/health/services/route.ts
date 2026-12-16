import { getHealth } from '@feature/backend/server';
import { logger } from '../../../../lib/config/logging';

// Backend health: reports the API's Spring Boot actuator health (getHealth in
// @feature/backend) so status badges can point at this app's domain and the
// backend URL stays out of public docs. Unlike /api/health (liveness of this
// process only), this reports the backend: 200 when actuator says UP, 503
// otherwise. Not used by any probe, so a backend outage never restarts or
// unroutes the frontend. Skipped by proxy.ts (no session needed).
//
// Only statuses leave this route, never actuator details. Components appear
// when the backend exposes them (dev: show-details=always; prod needs
// management.endpoint.health.show-components=always).
export const dynamic = 'force-dynamic';

const TIMEOUT_MS = 3000;
// Badge services and uptime monitors poll this publicly: reuse a recent
// result rather than forwarding every hit to the backend
const CACHE_TTL_MS = 15_000;

type Status = 'ok' | 'error';

interface ServicesHealth {
  status: Status;
  services: Record<string, Status>;
}

let cached: { at: number; body: ServicesHealth } | undefined;

async function checkBackend(): Promise<ServicesHealth> {
  const response = await getHealth({ timeout: TIMEOUT_MS });

  if (!response.success) {
    // Details stay in the server log: the response is public
    logger.warn({ err: response.error }, 'Backend health check failed');
    return { status: 'error', services: { api: 'error' } };
  }

  const up = response.data.status === 'UP';
  const services: Record<string, Status> = { api: up ? 'ok' : 'error' };
  for (const [name, component] of Object.entries(response.data.components ?? {})) {
    services[name] = component.status === 'UP' ? 'ok' : 'error';
  }
  return { status: up ? 'ok' : 'error', services };
}

export async function GET() {
  if (!cached || Date.now() - cached.at > CACHE_TTL_MS) {
    cached = { at: Date.now(), body: await checkBackend() };
  }
  const { body } = cached;
  return Response.json(body, {
    status: body.status === 'ok' ? 200 : 503,
    headers: { 'Cache-Control': 'no-store' },
  });
}
