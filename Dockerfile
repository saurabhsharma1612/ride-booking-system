# Builds the backend and packs it into an image that runs on any host.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sh mvnw --batch-mode --no-transfer-progress dependency:go-offline
COPY src src
RUN sh mvnw --batch-mode --no-transfer-progress -DskipTests package \
    && mv target/ride-booking-system-*.jar app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app
USER app
COPY --from=build /build/app.jar /app.jar
# Never the dev profile here: it adds accounts with public passwords.
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app.jar"]
