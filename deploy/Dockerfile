# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    sh ./gradlew --no-daemon --console=plain :server:bootJar -x test

FROM eclipse-temurin:25-jre
RUN groupadd --system --gid 10001 apex && useradd --system --uid 10001 --gid apex --no-create-home apex
WORKDIR /app
COPY --from=build /src/server/build/libs/apex-connect-server.jar /app/apex-connect-server.jar
USER apex
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/apex-connect-server.jar"]
