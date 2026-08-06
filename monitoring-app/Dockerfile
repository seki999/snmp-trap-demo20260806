FROM maven:3.9.11-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Compose の healthcheck が使用する軽量 HTTP クライアントを追加する。
RUN apk add --no-cache wget
COPY --from=build /build/target/monitoring-app.jar /app/monitoring-app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/monitoring-app.jar"]

