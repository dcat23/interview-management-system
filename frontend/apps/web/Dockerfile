# syntax=docker/dockerfile:1
# web: build from the workspace root, e.g.
#   docker build -f apps/web/Dockerfile -t web .
#   docker compose up web
ARG NODE_VERSION=24

FROM node:${NODE_VERSION}-alpine AS base
RUN apk add --no-cache libc6-compat

FROM base AS builder
WORKDIR /workspace
ENV NX_DAEMON=false NX_NO_CLOUD=true NEXT_TELEMETRY_DISABLED=1
RUN corepack enable && corepack prepare pnpm@11.9.0 --activate
COPY . .
RUN --mount=type=cache,id=pnpm-cache,target=/root/.local/share/pnpm/store pnpm install --frozen-lockfile
# NEXT_PUBLIC_* values are inlined at build time: declare them as build args, e.g.
#   ARG NEXT_PUBLIC_EXAMPLE
#   ENV NEXT_PUBLIC_EXAMPLE=$NEXT_PUBLIC_EXAMPLE
# Server-side variables are read at runtime (compose env_file / docker run --env-file).
# NEXT_OUTPUT=standalone switches next.config.js to a self-contained server
ENV NEXT_OUTPUT=standalone
RUN pnpm exec nx build web --skip-nx-cache

FROM base AS runner
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
# Standalone output mirrors the workspace layout: the server at apps/web/server.js,
# its build in dist/apps/web/.next
COPY --from=builder --chown=node:node /workspace/dist/apps/web/.next/standalone ./
COPY --from=builder --chown=node:node /workspace/dist/apps/web/.next/static ./dist/apps/web/.next/static
COPY --from=builder --chown=node:node /workspace/apps/web/public ./apps/web/public
USER node
EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:' + (process.env.PORT || 3000) + '/api/health').then((r) => process.exit(r.ok ? 0 : 1)).catch(() => process.exit(1))"
CMD ["node", "apps/web/server.js"]
