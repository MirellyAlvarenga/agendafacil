# ---- build ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Baixa as dependências numa camada separada para aproveitar o cache do Docker
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- runtime ----
FROM eclipse-temurin:17-jre
WORKDIR /app

ENV TZ=America/Sao_Paulo \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"

RUN useradd --system --uid 1001 agendafacil
USER agendafacil

COPY --from=build /workspace/target/agendafacil-*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
