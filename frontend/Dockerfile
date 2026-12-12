FROM node:26-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
# Only for a public demo. Anything given here is readable in the built site.
ARG VITE_DEMO_MODE=false
ARG VITE_DEMO_PASSWORD=
ENV VITE_DEMO_MODE=$VITE_DEMO_MODE VITE_DEMO_PASSWORD=$VITE_DEMO_PASSWORD
RUN npm run build

FROM nginx:alpine
COPY --from=build /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
