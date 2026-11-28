# Stage 1: Build JAR dengan Maven + Temurin JDK 17
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

COPY pom.xml .
RUN mvn -B -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Runtime JRE 17 (mendukung linux/arm64 dan linux/amd64)
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN groupadd -r parkease && useradd -r -g parkease parkease
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

COPY --from=build /workspace/target/*.jar /app/app.jar
RUN chown -R parkease:parkease /app

USER parkease

EXPOSE 8080

ENV JAVA_OPTS="-Xms256m -Xmx512m"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]