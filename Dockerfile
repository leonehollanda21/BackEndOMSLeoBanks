# ─────────────────────────────────────────────────────────────
# Stage 1 — Build com Maven + JDK 17
# ─────────────────────────────────────────────────────────────
FROM maven:3.9.7-eclipse-temurin-17 AS builder

WORKDIR /app

# Copia o pom primeiro para aproveitar cache de dependências
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Copia o código fonte e compila
COPY src ./src
RUN mvn package -DskipTests -q

# ─────────────────────────────────────────────────────────────
# Stage 2 — Runtime com JRE 17 slim (imagem final menor)
# ─────────────────────────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# Copia apenas o JAR gerado no stage anterior
COPY --from=builder /app/target/*.jar app.jar

EXPOSE 8082

ENTRYPOINT ["java", "-jar", "app.jar"]
