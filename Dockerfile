FROM node:22-alpine AS build
WORKDIR /app

COPY website/package.json website/package-lock.json ./website/
COPY dashboard/package.json dashboard/package-lock.json ./dashboard/
RUN npm ci --prefix website && npm ci --prefix dashboard

COPY website/ ./website/
COPY dashboard/ ./dashboard/
COPY contracts/ ./contracts/
RUN VITE_DASHBOARD_DEMO_URL='/dashboard/?key=demo' npm run build --prefix website \
    && npm run build --prefix dashboard

FROM nginx:alpine
COPY --from=build /app/website/dist/ /usr/share/nginx/html/
COPY --from=build /app/dashboard/dist/ /usr/share/nginx/html/dashboard/
