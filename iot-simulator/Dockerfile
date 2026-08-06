FROM maven:3.9.11-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/iot-simulator.jar /app/iot-simulator.jar
ENTRYPOINT ["java", "-jar", "/app/iot-simulator.jar"]

