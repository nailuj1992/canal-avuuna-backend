# Imagen del back para Railway (o cualquier host con Docker). Railway la construye desde el repositorio.

# --- Compilacion ---
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /src
COPY . .
# Las pruebas corren en CI (con Testcontainers); aqui solo se empaqueta.
RUN chmod +x gradlew && ./gradlew :app-service:bootJar -x test --no-daemon --console=plain

# --- Ejecucion ---
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S app && adduser -S -G app -h /app app
WORKDIR /app
COPY --from=build --chown=app:app /src/applications/app-service/build/libs/canal-avuuna-service.jar app.jar

# El perfil "prod" hace que la aplicacion se niegue a arrancar con configuracion de desarrollo (ver
# ProductionSafetyChecks). Railway pone un proxy delante: FORWARD_HEADERS_STRATEGY=framework para ver https.
# Para probar la imagen en local: -e SPRING_PROFILES_ACTIVE=default.
ENV SPRING_PROFILES_ACTIVE=prod \
    FORWARD_HEADERS_STRATEGY=framework \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k"

EXPOSE 8080
USER app

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD wget -qO- "http://localhost:${PORT:-8080}/actuator/health" >/dev/null || exit 1

# exec: la JVM pasa a ser el proceso principal y recibe SIGTERM (parada ordenada).
ENTRYPOINT ["/bin/sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
