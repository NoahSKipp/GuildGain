FROM node:22-alpine AS web-builder

WORKDIR /web

COPY web/package.json web/package-lock.json* ./
RUN npm install

COPY web ./
RUN npm run build

FROM node:22-alpine AS builder

WORKDIR /app

RUN apk add --no-cache openssl

COPY backend/package.json backend/package-lock.json* ./
RUN npm install

COPY backend/prisma ./prisma
RUN npx prisma generate

COPY backend/tsconfig.json ./
COPY backend/src ./src
RUN npm run build

FROM node:22-alpine AS runtime

LABEL org.opencontainers.image.source="https://github.com/NoahSKipp/GuildGain"
LABEL org.opencontainers.image.title="GuildGain (Web UI + API)"
LABEL org.opencontainers.image.description="Self-hosted gamified social fitness competition Web UI and REST API"

WORKDIR /app

RUN apk add --no-cache openssl wget \
  && addgroup -g 1001 -S appgroup \
  && adduser -u 1001 -S appuser -G appgroup

COPY backend/package.json ./
COPY --from=builder /app/node_modules ./node_modules
COPY --from=builder /app/prisma ./prisma
COPY --from=builder /app/dist ./dist
COPY --from=web-builder /web/dist ./public
COPY backend/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh

RUN chmod +x /usr/local/bin/docker-entrypoint.sh \
  && mkdir -p /app/uploads/avatars \
  && chown -R appuser:appgroup /app /app/uploads

ENV NODE_ENV=production
ENV PORT=8080
ENV HOST=0.0.0.0
ENV UPLOAD_DIR=/app/uploads
ENV WEB_DIST_DIR=/app/public

USER appuser

EXPOSE 8080

ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
CMD ["node", "dist/src/server.js"]
