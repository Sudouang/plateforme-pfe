# Étape 1 : build Angular
FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
# --ignore-scripts : aucun script d'installation tiers n'est exécuté (sécurité)
RUN npm ci --ignore-scripts
COPY . .
RUN npm run build -- --configuration production

# Étape 2 : Nginx sans droits administrateur (utilisateur non root, port 8080)
FROM nginxinc/nginx-unprivileged:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
EXPOSE 8080
