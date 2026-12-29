# Stage 1: Build the React + Vite application
FROM node:20-alpine AS builder
WORKDIR /app

COPY package.json package-lock.json* ./
RUN if [ -f package-lock.json ]; then npm ci; else npm install; fi

COPY . .
ARG VITE_API_URL=""
ARG VITE_CURRENCY_CODE="INR"
ENV VITE_API_URL=$VITE_API_URL
ENV VITE_CURRENCY_CODE=$VITE_CURRENCY_CODE
RUN npm run build

# Stage 2: Serve static bundle with Nginx + SPA fallback
FROM nginx:1.27-alpine AS runner
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
