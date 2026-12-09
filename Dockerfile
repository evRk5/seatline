# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
ARG MODULE=api
WORKDIR /build
COPY ${MODULE}/pom.xml .
COPY ${MODULE}/src src
RUN --mount=type=cache,target=/root/.m2/repository,sharing=locked \
    mvn -B -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
USER 10001
ENTRYPOINT ["java","-jar","app.jar"]
