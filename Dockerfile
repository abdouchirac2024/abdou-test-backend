# Étape 1 : build du jar avec Maven
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# On copie d'abord le pom seul : tant qu'il ne change pas, Docker réutilise
# le cache des dépendances et ne les retélécharge pas à chaque build.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# Étape 2 : exécution sur une image JRE légère
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# L'application ne tourne pas en root.
RUN addgroup -S app && adduser -S app -G app
USER app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# MaxRAMPercentage : l'offre gratuite de Render ne donne que 512 Mo de RAM,
# sans ce réglage la JVM dimensionne son tas sur la RAM de la machine hôte.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
