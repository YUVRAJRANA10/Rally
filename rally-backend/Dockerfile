# Stage 1: Build
FROM eclipse-adoptium:17-jdk-alpine AS builder
WORKDIR /workspace

# Copy Maven wrapper and POM first to leverage Docker layer caching
COPY mvnw pom.xml ./
COPY .mvn .mvn

RUN ./mvnw dependency:go-offline -B

# Copy source code and build JAR
COPY src src
RUN ./mvnw clean package -DskipTests -B

# Stage 2: Runtime
FROM eclipse-adoptium:17-jre-alpine
WORKDIR /app

RUN addgroup -S rally && adduser -S rally -G rally
USER rally

COPY --from=builder /workspace/target/*.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
