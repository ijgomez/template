FROM redis:8.0-alpine
COPY --chmod=755 docker-entrypoint-secrets.sh /usr/local/bin/docker-entrypoint-secrets.sh
COPY --chmod=755 healthcheck.sh /usr/local/bin/healthcheck.sh
ENTRYPOINT ["/usr/local/bin/docker-entrypoint-secrets.sh"]
EXPOSE 6379
HEALTHCHECK --interval=10s --timeout=5s --retries=5 \
  CMD /usr/local/bin/healthcheck.sh
