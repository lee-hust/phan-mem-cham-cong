##
## Build stage
##
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml ./pom.xml
RUN mvn -B dependency:go-offline
COPY src ./src
COPY services ./services
RUN mvn -B clean package -DskipTests

##
## Package stage
##
FROM eclipse-temurin:21-jre-alpine
COPY --from=build /app/target/chamcong.service.jar /usr/local/lib/chamcong.service.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/usr/local/lib/chamcong.service.jar"]
