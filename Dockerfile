# One image serves both the API and the React app (Spring Boot serves the Vite build from classpath:/static).
# Built by Render from render.yaml and by CI to make sure it still builds.

# ---- 1. Frontend ----
FROM node:22-slim AS frontend
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---- 2. Backend (with the frontend bundled in) ----
FROM eclipse-temurin:21-jdk AS backend
WORKDIR /src/backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -ntp -q dependency:resolve
COPY backend/src src
COPY --from=frontend /src/frontend/dist src/main/resources/static
# Never bake personal secrets into an image, even when building from a local checkout.
RUN rm -f src/main/resources/application-local*.properties \
    && ./mvnw -B -ntp -q -DskipTests package

# ---- 3. Runtime ----
FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --home /app app && mkdir -p /app/storage && chown app /app/storage
WORKDIR /app
COPY --from=backend /src/backend/target/backend-0.0.1-SNAPSHOT.jar app.jar
COPY docker/entrypoint.sh entrypoint.sh
USER app
# Render's free plan has 512 MB: cap the heap well below it and restart cleanly instead of thrashing.
ENV APP_STORAGE_DIR=/app/storage \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
EXPOSE 8081
ENTRYPOINT ["sh", "/app/entrypoint.sh"]
