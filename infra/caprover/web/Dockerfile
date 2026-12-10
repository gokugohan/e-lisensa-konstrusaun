# e-Lisensa web app on CapRover: the built apps/web/dist (deploy.py copies it here) served by nginx, which also proxies the API.
FROM nginx:1.27-alpine
RUN rm /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY nginx.conf /etc/nginx/conf.d/elisensa.conf
COPY dist /usr/share/nginx/html
EXPOSE 80
