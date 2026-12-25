# Stage 1: build the jar. Tests run in GitHub Actions, not here.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B -DskipTests package

# Stage 2: a small image with Java and the jar only.
FROM eclipse-temurin:21-jre
RUN useradd --system app
USER app
COPY --from=build /build/target/teamflow.jar /app.jar
EXPOSE 8080
# The settings keep the app inside the 512 MB of a free hosting plan.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-XX:+UseSerialGC", "-Xss512k", "-jar", "/app.jar"]
