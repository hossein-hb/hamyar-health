
# syntax=docker/dockerfile:1

# =========================
# Build Stage
# =========================
FROM node:22-alpine AS build

WORKDIR /app

# Copy dependency manifests first
COPY frontend/package.json frontend/package-lock.json ./

# Cache npm packages between builds
RUN --mount=type=cache,target=/root/.npm \
    npm ci

# Copy application source
COPY frontend/ ./

# Build production assets
RUN npm run build


# =========================
# Runtime Stage
# =========================
FROM nginx:alpine AS runtime

COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=build /app/dist/ /usr/share/nginx/html/

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]
