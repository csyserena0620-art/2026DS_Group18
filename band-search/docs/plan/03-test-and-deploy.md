# 03 · 從單元測試到部署

六個層級，前一層通過才進下一層。L1～L3 由 CI 在每個 PR 自動執行；L4～L6 在里程碑時手動執行。

| 層級 | 內容 | 誰 | 何時 | 是否連網 |
|---|---|---|---|---|
| L1 單元測試 | 每個類別單獨測試 | 各模組負責人 | 每個 PR | 否 |
| L2 元件測試 | 模組內多個類別合作（例如 Crawler + 假 Fetcher） | 各模組負責人 | 每個 PR | 否 |
| L3 整合測試 | Spring 啟動 + MockMvc + golden fixture，走完整流程 | A | 每個 PR | 否 |
| L4 人工驗收 | 依驗收表在瀏覽器上操作 | 全員輪流 | 每個里程碑 | 否（fixture 模式） |
| L5 現場煙霧測試 | live 模式抓真實網站 | B 主導 | v0.2、v1.0 前 | 是 |
| L6 部署 | Docker 映像檔 → Render | A | v1.0 | 是 |

## L1／L2 單元與元件測試

```powershell
cd band-search
.\mvnw.cmd test                              # 全部
.\mvnw.cmd test -Dtest=QueryParserTest       # 單一類別
.\mvnw.cmd test -Dtest="com.group18.band.rank.*Test"   # 單一套件
```

每個模組至少要涵蓋的案例（細節在各自的 prompt）：

| 模組 | 必測案例 |
|---|---|
| crawler | 佇列 FIFO／空佇列、標籤巢狀合法與交錯錯誤、script/style 不計入正文、相對網址轉絕對、循環連結只出現一次、深度與頁數上限、讀取失敗繼續爬 |
| query | 引號詞組、全形引號、引號未成對、空白輸入、大小寫、重複關鍵字合併、OrderedList 排序、不重疊計次、計畫書 A 頁 11／B 頁 9 |
| rank | 母頁 5 + 11 + 9 = 25、後序順序、重算不累加、K ≤ 0、候選少於 K、同分依網址、零分排除、子頁不單獨排名 |
| recommend | 三種目的的每個分支、缺答案、不合法答案、band 含空白 |
| logic／presentation | 單一種子失敗轉為 warning、k 超過上限被截斷、400 錯誤格式 |

## L3 整合測試

`band-search/src/test/java/com/group18/band/SearchIntegrationTest.java`（A）：

- 設定 `band.fetch-mode=fixture`、`band.seeds=https://golden.test/`、`band.fixture-dir=fixtures/golden`。
- `GET /api/search?q=演唱會 成名曲 曲風 樂團` → `results[0].totalScore == 25.0`、`ownScore == 5.0`、`topChildren` 有 2 筆且依 11、9 排序。
- `GET /api/search?q=` → 400；`GET /api/search?q="落日飛車` → 400，`message` 為「引號未成對」。
- `POST /api/recommend {"goal":"live"}` → `complete=false`、`missing=["taiwanOnly"]`。

CI 設定（A 在 skeleton 建立，`.github/workflows/ci.yml`）：

```yaml
name: CI
on:
  push:
    branches: [main]
  pull_request:
    branches: [main]
jobs:
  build:
    runs-on: ubuntu-latest
    defaults:
      run:
        working-directory: band-search
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
      - run: chmod +x mvnw
      - run: ./mvnw -B verify
```

## L4 人工驗收（每個里程碑）

```powershell
cd band-search
.\mvnw.cmd spring-boot:run          # 預設 fixture 模式
# 開 http://localhost:8080
```

| # | 操作 | 預期結果 | v0.1 | v0.2 | v0.3 |
|---|---|---|---|---|---|
| 1 | 搜尋 `落日飛車 演唱會` | 出現排名、分數、命中詞標籤 | ☐ | ☐ | ☐ |
| 2 | 搜尋 `"落日飛車 演唱會"` | 關鍵字清單只有一個詞組 | ☐ | ☐ | ☐ |
| 3 | 搜尋空白 | 顯示「請輸入關鍵字」，不送出 | ☐ | ☐ | ☐ |
| 4 | 搜尋 `"落日飛車` | 顯示「引號未成對」 | ☐ | ☐ | ☐ |
| 5 | 搜尋不存在的字 `zzqqxx` | 顯示查無結果 | ☐ | ☐ | ☐ |
| 6 | K 改成 5 | 最多 5 筆，分數遞減 | ☐ | ☐ | ☐ |
| 7 | 對照 `golden-cases.md` 手算任一筆分數 | 與畫面一致 | ☐ | ☐ | ☐ |
| 8 | 結果卡片顯示子頁連結 | 最多 3 個，依分數排序 | — | ☐ | ☐ |
| 9 | 探索：追蹤展演＋限定台灣＋樂團「告五人」 | 建議 `告五人 演唱會 台灣`，按下後自動搜尋 | — | — | ☐ |
| 10 | 探索：只選「追蹤展演」 | 提示補答是否限定台灣 | — | — | ☐ |
| 11 | 手機寬度 375px | 版面不破 | — | — | ☐ |

## L5 現場煙霧測試（live 模式）

```powershell
$env:BAND_FETCHMODE = "hybrid"
.\mvnw.cmd spring-boot:run
```

- 第一次搜尋會爬網頁，需要較久（記錄秒數）；第二次搜尋應在 1 秒內回應（快取生效）。
- 記錄每個種子網址的成功／失敗，與 `fixtures/README.md` 比對；畫面上的 warning 數量應等於失敗數。
- 發現網站改版讀不到內容時：更新快照或從 `band.seeds` 移除，開 `fix/b-...` PR。

## L6 部署

### Dockerfile（`band-search/Dockerfile`）

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN chmod +x mvnw && ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/band-search.jar app.jar
ENV BAND_FETCHMODE=hybrid
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

本機驗證（需安裝 Docker Desktop）：

```powershell
cd band-search
docker build -t band-search .
docker run --rm -p 8080:8080 band-search
```

### Render（免費方案）

1. 登入 render.com，用 GitHub 帳號授權存取 repo。
2. New → Web Service → 選擇本 repo；Root Directory 填 `band-search`；Runtime 選 Docker。
3. Environment 加入 `BAND_FETCHMODE=hybrid`（Render 會自動提供 `PORT`，`server.port=${PORT:8080}` 已經會讀取）。
4. Auto-Deploy 設成只追蹤 `main`，因此**只有合併進 main 的程式會上線**。
5. 部署後依 L4 驗收表在線上網址重跑一次。

注意：免費方案閒置一段時間後會休眠，第一次開啟要等幾十秒。**demo 當天請提早開啟網頁喚醒服務**，並準備本機 fixture 模式作為備案。

### 發版

全部驗收通過 → A 在 `main` 打 `v1.0.0` tag、建立 GitHub Release，附上線上網址、驗收表結果與已知限制。
