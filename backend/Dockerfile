# Étape 1 : compilation avec le JDK
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Plugin nommé en entier : pas de téléchargement de l'index des préfixes de plugins.
RUN ./mvnw -B -q org.apache.maven.plugins:maven-dependency-plugin:3.11.0:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests
# Le jar est extrait : les bibliothèques deviennent de vrais fichiers dans lib/, chargés par Java
# lui-même et non par le chargeur de jars imbriqués de Spring Boot.
RUN java -Djarmode=tools -jar target/backend-*.jar extract --destination extrait --application-filename app.jar

# Étape 2 : image d'exécution légère
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 1001 pfe
# Les bibliothèques d'abord : elles changent rarement, leur couche reste en cache.
COPY --from=build /app/extrait/lib lib
COPY --from=build /app/extrait/app.jar app.jar
# US-56 : la bibliothèque qui découpe le texte copie sa partie native dans ce dossier. L'utilisateur pfe n'a pas de
# dossier personnel. « offline » lui interdit tout téléchargement.
ENV DJL_CACHE_DIR=/tmp/djl
# ONNX Runtime enverrait sinon des données techniques à Microsoft. Sans cette ligne, le modèle refuse de s'ouvrir.
ENV ORT_DISABLE_TELEMETRY=1
USER pfe
EXPOSE 8080
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-Dai.djl.offline=true", "-jar", "app.jar"]
