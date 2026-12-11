# Etape 1 : build du jar avec Maven
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# On copie d'abord le pom seul : tant qu'il ne change pas, Docker reutilise
# le cache des dependances et ne les retelecharge pas a chaque build.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# Etape 2 : execution sur une image JRE legere
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# L'application ne tourne pas en root.
RUN addgroup -S app && adduser -S app -G app
USER app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# MaxRAMPercentage : l'offre gratuite de Render ne donne que 512 Mo de RAM,
# sans ce reglage la JVM dimensionne son tas sur la RAM de la machine hote.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
