# Multi-stage Cloud-Native Non-Root build for React Vite SPA (OpenShift restricted-v2 SCC)
FROM node:20-alpine AS build
WORKDIR /app

COPY package*.json ./
RUN npm ci

COPY . .
RUN npm run build

# Production Non-Root Nginx stage (port 8080)
FROM nginxinc/nginx-unprivileged:alpine

USER 0
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Grant group 0 permissions for OpenShift arbitrary UID (restricted-v2)
RUN mkdir -p /var/cache/nginx /var/run /var/log/nginx /tmp/nginx && \
    chgrp -R 0 /var/cache/nginx /var/run /var/log/nginx /usr/share/nginx/html /etc/nginx/conf.d /tmp/nginx && \
    chmod -R g=u /var/cache/nginx /var/run /var/log/nginx /usr/share/nginx/html /etc/nginx/conf.d /tmp/nginx

USER 1001

EXPOSE 8080

CMD ["nginx", "-g", "daemon off;"]
