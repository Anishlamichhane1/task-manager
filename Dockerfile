# ---- Stage 1: build the jar with Maven ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
# Copy pom.xml first so dependency downloads are cached between builds
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

# ---- Stage 2: run it on a small JRE-only image ----
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/task-manager-*.jar app.jar
# Free hosting tiers have ~512 MB RAM and a fraction of a CPU: cap the heap so the JVM fits,
# and use only the fast C1 JIT compiler, which roughly halves startup time on a slow CPU
ENV JAVA_OPTS="-Xmx350m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
