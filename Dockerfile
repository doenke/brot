# syntax=docker/dockerfile:1

# The JavaScript is built once, natively on the CI machine – not again for every platform under emulation.
FROM --platform=$BUILDPLATFORM node:22-alpine AS build
RUN corepack enable
WORKDIR /app
COPY pnpm-lock.yaml pnpm-workspace.yaml package.json ./
COPY packages/shared/package.json packages/shared/
COPY apps/server/package.json apps/server/
COPY apps/web/package.json apps/web/
# Skips native builds (better-sqlite3): only the bundlers run here, the runtime dependencies come from the deps stage.
RUN pnpm install --frozen-lockfile --ignore-scripts
COPY . .
# x.yy.zzz, computed by CI (scripts/version.mjs); declared late so it does not invalidate the install layer.
ARG APP_VERSION=dev
RUN APP_VERSION=$APP_VERSION pnpm --filter @brot/web build \
 && pnpm --filter @brot/server build

# Production dependencies for the target platform (native parts: better-sqlite3, sharp).
FROM node:22-alpine AS deps
RUN apk add --no-cache python3 make g++ && corepack enable
WORKDIR /app
COPY pnpm-lock.yaml pnpm-workspace.yaml package.json ./
COPY packages/shared/package.json packages/shared/
COPY apps/server/package.json apps/server/
COPY apps/web/package.json apps/web/
RUN pnpm --filter @brot/server deploy --prod --legacy /out

FROM node:22-alpine
ARG APP_VERSION=dev
LABEL org.opencontainers.image.version=$APP_VERSION \
      org.opencontainers.image.source=https://github.com/doenke/brot
WORKDIR /app
ENV APP_VERSION=$APP_VERSION \
    NODE_ENV=production \
    PORT=38417 \
    DATA_DIR=/data \
    WEB_DIST=/app/web \
    MIGRATIONS_DIR=/app/drizzle
COPY --from=deps /out/package.json ./package.json
COPY --from=deps /out/node_modules ./node_modules
COPY --from=build /app/apps/server/dist ./dist
COPY --from=build /app/apps/server/drizzle ./drizzle
COPY --from=build /app/apps/web/dist ./web
# Fails the build if a native module has no binary for this platform.
RUN node -e "require('better-sqlite3'); require('sharp')"
RUN mkdir -p /data && chown node:node /data
USER node
VOLUME /data
EXPOSE 38417
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s CMD wget -qO- "http://127.0.0.1:${PORT}/healthz" || exit 1
CMD ["node", "dist/main.js"]
