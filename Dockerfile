#FROM gradle:8.10-jdk21 AS build
#WORKDIR /app
#COPY . .
#RUN gradle buildFatJar --no-daemon
#
#FROM eclipse-temurin:21-jre
#WORKDIR /app
#COPY --from=build /app/build/libs/*-all.jar app.jar
#EXPOSE 8080
#ENTRYPOINT ["java", "-jar", "app.jar"]

FROM gradle:8.10-jdk21 AS build
WORKDIR /app
COPY . .
RUN gradle installDist --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /app/build/install/* ./

EXPOSE 8080

CMD ["bin/handZ-server"]