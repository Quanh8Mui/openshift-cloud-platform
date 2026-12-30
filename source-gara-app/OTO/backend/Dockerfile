# Multi-stage Cloud-Native Non-Root build for Spring Boot (OpenShift restricted-v2 SCC)
FROM maven:3.9.6-eclipse-temurin-17-alpine AS build
WORKDIR /app

# Cache dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Build application
COPY src ./src
RUN mvn clean package -DskipTests -B

# Runtime stage (Non-root, random UID in group 0 compatible)
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

COPY --from=build /app/target/*.jar /app/app.jar

# Grant group 0 write permissions for OpenShift arbitrary UID (restricted-v2)
RUN mkdir -p /app/tmp && \
    chgrp -R 0 /app && \
    chmod -R g=u /app

USER 1001

EXPOSE 8080

ENV SERVER_PORT=8080
ENV JAVA_OPTS="-Xms128m -Xmx320m -XX:MaxMetaspaceSize=128m -Djava.io.tmpdir=/app/tmp"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
