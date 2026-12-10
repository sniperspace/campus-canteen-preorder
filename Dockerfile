# ---- build stage: uses the official Maven image, so no wrapper download at build time ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy the POM first so dependency layers are cached between builds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src/ src/
RUN mvn -B -q -DskipTests package

# ---- run stage: small JRE image ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar

# Render sets $PORT; fall back to 8080 locally
ENV PORT=8080
EXPOSE 8080

# $PORT is expanded by sh at container start
ENTRYPOINT ["sh", "-c", "java -XX:MaxRAMPercentage=75 -jar app.jar --server.port=${PORT}"]
