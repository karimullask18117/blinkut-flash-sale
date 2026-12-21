FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY notification-worker/target/notification-worker-1.0.0.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
