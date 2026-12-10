# e-Lisensa API on CapRover: the jar built by `mvn package` (deploy.py copies it here as app.jar). Internal only: the web app's
# nginx proxies /api, /oauth2 and /login/oauth2 to it, so the browser sees one origin (backend-for-frontend).
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --no-create-home app
COPY app.jar /app/app.jar
USER app
# Cap the heap instead of letting the JVM size itself on the whole machine.
ENV JAVA_TOOL_OPTIONS="-Xms256m -Xmx768m"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
