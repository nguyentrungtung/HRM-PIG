# syntax=docker/dockerfile:1
# React SPA (Vite) — build static assets, serve with unprivileged nginx on :8080.
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.27-alpine AS runtime
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
# nginx-unprivileged already runs as uid 101; declared explicitly for scanners (trivy DS-0002).
USER 101
EXPOSE 8080
