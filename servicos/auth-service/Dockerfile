# Constrói o artefato com o wrapper versionado do projeto.
FROM eclipse-temurin:25-jdk-noble AS builder
WORKDIR /workspace
COPY . .
RUN chmod +x ./gradlew && ./gradlew bootJar --no-daemon

# Mantém apenas o runtime e o JAR no contêiner da aplicação.
FROM eclipse-temurin:25-jre-noble
WORKDIR /app
COPY --from=builder /workspace/build/libs/*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
