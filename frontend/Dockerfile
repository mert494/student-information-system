FROM node:24-bookworm-slim@sha256:115c0283a4266dd3efe6c0cd3841738842d8fd66fb8b4fd2eebbaee2ff7d27b8 AS build
WORKDIR /workspace
COPY package.json package-lock.json ./
RUN --mount=type=cache,id=sis-s4-03-npm,target=/root/.npm \
    npm ci --no-fund --no-audit
COPY . .
RUN node --version && npm --version && npm run build -- --mode container && npm run test:coverage

FROM scratch AS validation-reports
COPY --from=build /workspace/reports/ /reports/
COPY --from=build /workspace/coverage/ /coverage/
COPY --from=build /workspace/dist/ /dist/

FROM nginx:stable-alpine@sha256:83cc137be6094da4a311e2882a048eb15d463ff06250f4c05dd611d27468bdce AS runtime
COPY nginx.conf /etc/nginx/nginx.conf
# Replace the base image's sample page; ship only the built product entry/assets.
RUN rm -f /usr/share/nginx/html/index.html /usr/share/nginx/html/50x.html
COPY --from=build /workspace/dist/ /usr/share/nginx/html/
USER 101:101
# Syntax validation only; substitute DNS solely in this temporary validation copy.
# No server is started and the shipped configuration keeps the Compose service name.
RUN sed 's/backend:8080/127.0.0.1:8080/g' /etc/nginx/nginx.conf > /tmp/nginx-config-test.conf \
    && nginx -t -c /tmp/nginx-config-test.conf \
    && rm /tmp/nginx-config-test.conf
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=6 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/healthz || exit 1
ENTRYPOINT ["nginx"]
CMD ["-g", "daemon off;"]

