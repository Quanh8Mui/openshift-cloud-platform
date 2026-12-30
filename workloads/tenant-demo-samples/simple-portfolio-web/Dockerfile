# Dockerfile chuẩn Non-Root cho Website tĩnh trên OpenShift 4 (restricted-v2 SCC)
FROM nginxinc/nginx-unprivileged:alpine

USER 0
COPY index.html /usr/share/nginx/html/index.html
RUN chgrp -R 0 /usr/share/nginx/html /var/cache/nginx /var/run /var/log/nginx && \
    chmod -R g=u /usr/share/nginx/html /var/cache/nginx /var/run /var/log/nginx

USER 1001
EXPOSE 8080
CMD ["nginx", "-g", "daemon off;"]
