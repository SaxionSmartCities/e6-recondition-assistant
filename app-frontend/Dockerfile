# Multi-stage Dockerfile for app-frontend (React SPA + Nginx)
# Stage 1: Generate OpenAPI TypeScript client models from backend spec
FROM eclipse-temurin:21-jdk AS openapi-generator
WORKDIR /workspace

COPY gradlew gradlew
COPY gradle/ gradle/
COPY build.gradle settings.gradle gradle.properties ./
COPY config/ config/
COPY app-server/build.gradle app-server/
COPY app-server/src/main/api-spec/ app-server/src/main/api-spec/
COPY app-frontend/build.gradle app-frontend/package.json app-frontend/
RUN chmod +x gradlew && ./gradlew :app-frontend:openApiGenerate --no-daemon

# Stage 2: Node.js build stage
FROM node:22-alpine AS builder
WORKDIR /app

# Copy dependency specifications and install cleanly
COPY app-frontend/package.json app-frontend/package-lock.json ./
RUN npm ci

# Copy generated OpenAPI models from Stage 1
COPY --from=openapi-generator /workspace/app-frontend/build/generated ./build/generated

# Copy frontend source files
COPY app-frontend/ ./

# Build arguments for Vite environment variables
ARG VITE_BACKEND_API_URL=""
ARG VITE_KEYCLOAK_URL="https://idm.data-ai-lab.nl"
ARG VITE_KEYCLOAK_REALM="recaf"
ARG VITE_KEYCLOAK_CLIENT_ID="reconditioner-app"

ENV VITE_BACKEND_API_URL=$VITE_BACKEND_API_URL \
    VITE_KEYCLOAK_URL=$VITE_KEYCLOAK_URL \
    VITE_KEYCLOAK_REALM=$VITE_KEYCLOAK_REALM \
    VITE_KEYCLOAK_CLIENT_ID=$VITE_KEYCLOAK_CLIENT_ID

# Run typecheck and bundle production assets
RUN npm run build

# Stage 3: Nginx runtime
FROM nginx:alpine

# Copy built static assets
COPY --from=builder /app/dist /usr/share/nginx/html

# Copy custom reverse proxy and SPA configuration
COPY docker/nginx/nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD wget -qO- http://localhost/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]
