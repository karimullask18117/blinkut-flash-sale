FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY inventory-service/target/inventory-service-1.0.0.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
