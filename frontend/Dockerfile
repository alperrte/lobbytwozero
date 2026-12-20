# syntax=docker/dockerfile:1
# LTZ frontend imajı: Next.js üretim derlemesi (standalone çıktı), root olmayan kullanıcıyla.
# Compose'taki `frontend` servisi kullanır; derleme bağlamı frontend/ klasörüdür (bkz. frontend/.dockerignore).
# NEXT_PUBLIC_* değerleri DERLEME ZAMANINDA koda gömülür: değiştirince imajı yeniden derleyin (node ops/dev.mjs rebuild frontend).

FROM node:24-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund

FROM node:24-alpine AS build
WORKDIR /app
# Tarayıcının çağırdığı adresler; tüm API çağrıları istemci tarafındadır (sunucu tarafı API çağrısı yok).
ARG NEXT_PUBLIC_API_BASE_URL=http://localhost:5080
ARG NEXT_PUBLIC_SITE_URL=http://localhost:5001
ENV NEXT_PUBLIC_API_BASE_URL=$NEXT_PUBLIC_API_BASE_URL \
    NEXT_PUBLIC_SITE_URL=$NEXT_PUBLIC_SITE_URL \
    LTZ_STANDALONE=1 \
    NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npx next build

FROM node:24-alpine AS runtime
WORKDIR /app
ENV NODE_ENV=production \
    PORT=3000 \
    HOSTNAME=0.0.0.0 \
    NEXT_TELEMETRY_DISABLED=1
RUN addgroup -S ltz && adduser -S -G ltz ltz
COPY --from=build --chown=ltz:ltz /app/public ./public
COPY --from=build --chown=ltz:ltz /app/.next/standalone ./
COPY --from=build --chown=ltz:ltz /app/.next/static ./.next/static
USER ltz
EXPOSE 3000
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
  CMD node -e "fetch('http://127.0.0.1:3000/robots.txt').then(r => process.exit(r.ok ? 0 : 1), () => process.exit(1))"
CMD ["node", "server.js"]
