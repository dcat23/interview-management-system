/**
 * [get-health]
 * next-feature@0.2.4
 * December 15th 2026, 7:02:51 pm
 */

export type GetHealthRequest = {
  /** Request timeout in ms; health probes want a short one */
  timeout?: number;
};
export type GetHealthResponse = Health;

/**
 * Spring Boot actuator health (GET /actuator/health). `components` is present
 * only when the backend exposes them (management.endpoint.health
 * .show-components / show-details).
 *
 * [health]
 * next-feature@0.2.4
 * December 15th 2026, 7:02:51 pm
 */
export interface Health {
  status: HealthStatus;
  components?: Record<string, Health>;
}

/** Actuator's built-in statuses; custom indicators may add others */
export type HealthStatus = 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN' | (string & {});
