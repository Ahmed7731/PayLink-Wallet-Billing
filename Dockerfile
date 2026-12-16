FROM public.ecr.aws/docker/library/maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY config config
RUN mvn -B dependency:go-offline
COPY src src
RUN mvn -B -DskipTests -Dcheckstyle.skip=true package

FROM public.ecr.aws/docker/library/eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home paylink
COPY --from=build /app/target/paylink.jar app.jar
USER paylink
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
