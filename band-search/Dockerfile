# 樂團資訊搜尋引擎：多階段建置。負責人：A
# 本機：docker build -t band-search .   然後   docker run --rm -p 8080:8080 band-search

# ---- 第 1 階段：用 JDK 編譯並打包 ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# 先只複製 Maven 設定並下載依賴；pom.xml 沒變時這一層會沿用快取，重建快很多
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
# 測試已由 CI 執行，這裡跳過以縮短部署時間
RUN ./mvnw -B -q -DskipTests package

# ---- 第 2 階段：只用 JRE 執行，映像檔較小 ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# 不用 root 執行
RUN useradd --system --no-create-home app
USER app

COPY --from=build /app/target/band-search.jar app.jar

# 部署預設 hybrid：先連真實網站，失敗再改用 fixture 快照（可用環境變數覆寫）
ENV BAND_FETCHMODE=hybrid
# 讓 JVM 依容器記憶體決定堆積大小（Render 免費方案只有 512MB）
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

# Render 會提供 PORT 環境變數；application.properties 的 server.port=${PORT:8080} 會讀取它
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
