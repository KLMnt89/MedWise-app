FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src
RUN chmod +x mvnw && ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/healthos-0.0.1-SNAPSHOT.jar app.jar
# H2 by default. Attach Postgres later by setting DATABASE_URL (jdbc or postgres://).
# Everyone must bring their own device key: no shared records on a public server.
ENV HEALTHOS_REQUIRE_DEVICE_KEY=true
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
