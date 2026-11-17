# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
RUN chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 portfolio \
    && useradd --system --uid 10001 --gid portfolio portfolio
WORKDIR /app
COPY --from=build --chown=portfolio:portfolio /workspace/target/*.jar app.jar
USER portfolio
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
