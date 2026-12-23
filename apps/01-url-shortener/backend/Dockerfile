FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r shortener && useradd -r -g shortener shortener
COPY --from=build --chown=shortener:shortener /app/target/url-shortener-0.1.0.jar app.jar
USER shortener
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
