FROM node:22-alpine AS builder

WORKDIR /app

RUN apk add --no-cache openssl

COPY package.json ./
RUN npm install

COPY prisma ./prisma
RUN npx prisma generate

COPY tsconfig.json ./
COPY src ./src
RUN npm run build

FROM node:22-alpine AS runtime

LABEL org.opencontainers.image.source="https://github.com/NoahSKipp/GuildGain"
LABEL org.opencontainers.image.title="GuildGain API"
LABEL org.opencontainers.image.description="Self-hosted gamified social fitness competition REST API"

WORKDIR /app

RUN apk add --no-cache openssl wget \
  && addgroup -g 1001 -S appgroup \
  && adduser -u 1001 -S appuser -G appgroup

COPY package.json ./
COPY --from=builder /app/node_modules ./node_modules
COPY --from=builder /app/prisma ./prisma
COPY --from=builder /app/dist ./dist
COPY docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh

RUN chmod +x /usr/local/bin/docker-entrypoint.sh \
  && mkdir -p /app/uploads/avatars \
  && chown -R appuser:appgroup /app /app/uploads

ENV NODE_ENV=production
ENV PORT=8080
ENV HOST=0.0.0.0
ENV UPLOAD_DIR=/app/uploads

USER appuser

EXPOSE 8080

ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
CMD ["node", "dist/src/server.js"]
