# M8.4：项目实际用 Java 17（大纲示例是 21，这里按项目版本对齐）
FROM eclipse-temurin:17-jre
WORKDIR /app
# 先在项目根目录执行 mvn clean package -DskipTests 生成 jar，再 docker compose build
COPY target/spring-ai-company-knowledge-agent-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
