import { z } from 'zod';

export const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'production']),
  /* schema start */
  BACKEND_API_URL: z.string(),
  /** The backend's URL as the browser reaches it, for OAuth sign-in redirects. Defaults to BACKEND_API_URL. */
  BACKEND_PUBLIC_URL: z.string().optional(),
  /* schema end */
});

declare global {
  // eslint-disable-next-line @typescript-eslint/no-namespace
  namespace NodeJS {
    // eslint-disable-next-line @typescript-eslint/no-empty-interface, @typescript-eslint/no-empty-object-type
    interface ProcessEnv extends z.infer<typeof envSchema> {}
  }
}

export const NODE_ENV = process.env.NODE_ENV;
/* vars start */
export const BACKEND_API_URL = process.env.BACKEND_API_URL;
export const BACKEND_PUBLIC_URL = (process.env.BACKEND_PUBLIC_URL || process.env.BACKEND_API_URL || '').replace(/\/$/, '');
/* vars end */
