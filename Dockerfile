FROM maven:3.9.16-eclipse-temurin-21 AS build
RUN useradd --create-home --uid 10001 builder
USER builder
WORKDIR /home/builder
ENV MAVEN_CONFIG=/home/builder/.m2
COPY pom.xml ./
COPY src/ src/
RUN mvn -B -ntp verify
CMD ["mvn", "-o", "-q", "-Dtest=WarehouseDemoTest", "test"]

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN mkdir data && chown 10001:10001 data
COPY --from=build /home/builder/target/device-monitoring-*.jar app.jar
USER 10001:10001
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
