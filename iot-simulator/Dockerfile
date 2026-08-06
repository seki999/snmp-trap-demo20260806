FROM maven:3.9.11-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S -g 10001 app \
    && adduser -S -D -H -u 10001 -G app app
COPY --from=build /build/target/iot-simulator.jar /app/iot-simulator.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/iot-simulator.jar"]
