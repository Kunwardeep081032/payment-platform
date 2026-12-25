# Runs one service from its jar. Build the jars first:  mvn -DskipTests package
# The compose file passes MODULE, for example user-service.
FROM eclipse-temurin:21-jre
ARG MODULE
WORKDIR /app
RUN useradd --system --uid 10001 app
COPY ${MODULE}/target/${MODULE}-0.0.1-SNAPSHOT.jar app.jar
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
