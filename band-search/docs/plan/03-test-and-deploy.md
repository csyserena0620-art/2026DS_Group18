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

內容以 [Dockerfile](../../Dockerfile) 為準，這裡只說明設計：

- **多階段建置**：`eclipse-temurin:21-jdk` 編譯打包 → `eclipse-temurin:21-jre` 執行，映像檔不含 JDK 與原始碼。
- **依賴快取**：先複製 `pom.xml`、`mvnw`、`.mvn/` 並執行 `dependency:go-offline`，`pom.xml` 沒變時重建只需重新編譯。
- 建置時 `-DskipTests`（測試已由 CI 在 PR 階段跑過）；以非 root 使用者執行。
- 預設 `BAND_FETCHMODE=hybrid`；`JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75` 讓 JVM 依容器記憶體決定堆積大小。
- `.dockerignore` 排除 `target/`、`docs/`，避免把本機建置結果送進映像檔。

本機驗證（需安裝並**先開啟** Docker Desktop）：

```powershell
cd band-search
docker build -t band-search .
docker run --rm -p 8080:8080 band-search
# 另開視窗：
curl.exe http://localhost:8080/               # 首頁
curl.exe http://localhost:8080/api/sources    # 15 個種子網址
# 想用 fixture 模式跑：docker run --rm -p 8080:8080 -e BAND_FETCHMODE=fixture band-search
```

### Render（免費方案）

只需設定一次（A 負責）：

1. 登入 [render.com](https://render.com)，用 GitHub 帳號登入，並授權 Render 存取本 repo。
2. **New → Web Service** → 選擇本 repo，依下表填寫：

   | 欄位 | 值 |
   |---|---|
   | Name | `band-search`（會成為網址 `https://band-search-xxxx.onrender.com`） |
   | Language／Runtime | Docker |
   | Branch | `main` |
   | Root Directory | `band-search` |
   | Dockerfile Path | `./Dockerfile`（相對於 Root Directory） |
   | Instance Type | Free |

3. **Environment Variables**：加入 `BAND_FETCHMODE=hybrid`（映像檔已有預設值，寫在這裡方便日後在網頁上切換成 `fixture`）。**不要**設定 `PORT`，Render 會自動提供，`server.port=${PORT:8080}` 會讀取它。
4. **Advanced → Health Check Path** 填 `/api/sources`（不會觸發爬蟲，回應快）。
5. **Auto-Deploy**：選 *After CI Checks Pass*（若沒有此選項就選 *On Commit*）。因為只追蹤 `main` 且 `main` 受分支保護，**只有通過 CI 並合併進 main 的程式會上線**；Root Directory 設為 `band-search` 後，只改 `HW8_group18/` 的 commit 不會觸發重新部署。
6. 按 **Create Web Service**，第一次建置約 3～5 分鐘；Logs 出現 `Started BandSearchApplication` 即完成。
7. 打開線上網址確認首頁與 `/api/sources`；之後每個里程碑依 L4 驗收表在線上網址重跑一次，並把網址寫進 `README.md`。

部署失敗時：先看 Render 的 **Logs**；在本機用相同指令 `docker build` 重現，修好後走一般 PR 流程（`fix/a-...`）。要回到上一版，可在 Render 的 **Events** 對舊的部署按 *Rollback*。

注意：免費方案閒置一段時間後會休眠，第一次開啟要等幾十秒。**demo 當天請提早開啟網頁喚醒服務**，並準備本機 fixture 模式作為備案。

### 發版

全部驗收通過 → A 在 `main` 打 `v1.0.0` tag、建立 GitHub Release，附上線上網址、驗收表結果與已知限制。
