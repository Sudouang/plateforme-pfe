# Étape 1 : compilation avec le JDK
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Plugin nommé en entier : pas de téléchargement de l'index des préfixes de plugins.
RUN ./mvnw -B -q org.apache.maven.plugins:maven-dependency-plugin:3.11.0:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# Étape 2 : image d'exécution légère
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 1001 pfe
COPY --from=build /app/target/backend-*.jar app.jar
USER pfe
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
