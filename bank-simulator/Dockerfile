FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /src/target/bank-simulator-*.jar app.jar
RUN mkdir data && chown 1000 data
VOLUME /app/data
USER 1000
EXPOSE 8090
ENTRYPOINT ["java", "-jar", "app.jar"]
