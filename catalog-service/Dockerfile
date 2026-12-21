FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY catalog-service/target/catalog-service-1.0.0.jar app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
