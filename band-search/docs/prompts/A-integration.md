# Prompt A · 整合負責人

使用方式：在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），把下方 `---` 之間的內容整段貼上。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。
任務 1 已完成。**任務 2、3 現在就能做，不用等任何人**；只有任務 4（整合測試）要等其他人的模組合併後再做。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做一個「樂團資訊搜尋引擎」：使用者輸入樂團名稱與關鍵字，系統爬取指定網站，依「關鍵字出現次數 × 權重」計分，把子頁分數加總回母頁，最後用 Min-Heap 取前 K 名。

我是角色 A（整合負責人）。

## 必讀
1. `band-search/docs/plan/01-architecture.md`：介面合約，所有類別名稱、方法簽章、REST API、設定值都以它為準，不可自行更改。
2. `band-search/CONTRIBUTING.md`：分支與 PR 規則。
3. `HW8_group18/`：HW8 作業（與期末專案完全分開），可參考它的 `pom.xml` 與 Maven Wrapper（Spring Boot 4.1.1、Java 21），但**不要修改它**。

## 我能修改的路徑
`band-search/pom.xml`、`band-search/Dockerfile`、`.github/`、`band-search/src/main/java/com/group18/band/` 下的 `BandSearchApplication.java`、`config/`、`model/`、`presentation/`、`logic/`，以及 `application.properties` 和整合測試。其他人的套件只有在**任務 1 建立空殼**時可以動。

## 任務 1：Skeleton（✅ 已完成並推上 main，從任務 2 開始即可；以下保留供參考）
1. 在現有的 `band-search/` 資料夾內建立 Maven 專案（資料夾內已有 docs/ 與 CONTRIBUTING.md，保留不動）（含 mvnw、mvnw.cmd、.mvn/），artifactId `band-search`，`<finalName>band-search</finalName>`，加入 jsoup（查 Maven Central 最新穩定版）。
2. 依 01-architecture.md §5 建立所有 `model/` record。
3. 依 §6 為**每個模組的每個類別**建立空殼：簽章完全一致，方法內容寫 `throw new UnsupportedOperationException("TODO(負責人代號)");`，每個類別加上一行 Javadoc 說明用途與負責人。
4. `application.properties` 依 §8 填入，`band.seeds` 放計畫書的 20 個網址（下方附清單），用 `BandProperties`（`@ConfigurationProperties("band")`）讀取。
5. 建立 `.github/workflows/ci.yml`：push 到 main 與所有指向 main 的 PR 都要跑 `./mvnw -B verify`（working-directory `band-search`，Temurin 21，啟用 Maven 快取，先 `chmod +x mvnw`）。job 名稱叫 `build`。
6. 建立 `.github/pull_request_template.md`（內容照 CONTRIBUTING.md §5）。
7. 執行 `git update-index --chmod=+x band-search/mvnw`，避免 Linux CI 無法執行。
8. 確認 `.\mvnw.cmd verify` 通過，應用程式能啟動，首頁顯示一個暫時頁面。

種子網址（計畫書 A–T；中文網址一律保留百分比編碼，properties 檔只放 ASCII）：
```
https://streetvoice.com/explore/
https://streetvoice.com/sunsetrollercoaster/
https://blow.streetvoice.com/
https://kktix.com/events?category_id=1
https://www.indievox.com/activity/list
https://www.legacy.com.tw/
https://zh.wikipedia.org/zh-tw/%E8%90%BD%E6%97%A5%E9%A3%9B%E8%BB%8A
https://zh.wikipedia.org/zh-tw/%E8%8D%89%E6%9D%B1%E6%B2%92%E6%9C%89%E6%B4%BE%E5%B0%8D
https://zh.wikipedia.org/zh-tw/%E5%8F%B0%E7%81%A3%E6%A8%82%E5%9C%98%E5%88%97%E8%A1%A8
https://tixcraft.com/activity
https://zh.wikipedia.org/zh-tw/%E6%BB%85%E7%81%AB%E5%99%A8%E6%A8%82%E5%9C%98
https://zh.wikipedia.org/zh-tw/%E5%91%8A%E4%BA%94%E4%BA%BA
https://zh.wikipedia.org/zh-tw/%E5%A4%A7%E8%B1%A1%E9%AB%94%E6%93%8D
https://zh.wikipedia.org/zh-tw/%E5%A4%A7%E6%B8%AF%E9%96%8B%E5%94%B1
https://www.zepp.co.jp/hall/newtaipei/
https://thewalllivehouse.kktix.cc/
https://vagabondfest.kktix.cc/
https://today.line.me/tw/v2/tab/music
https://tw.news.yahoo.com/entertainment/music
https://kma.kkbox.com/article/
```

## 任務 2：Business Logic 與 API（分支 `feat/a-facade-api`）
1. `config/AppConfig`：用 `@Bean` 組裝 B、C、D、E 的純 Java 類別。依 `band.fetch-mode` 選擇 `JsoupFetcher`／`FixtureFetcher(band.fixture-dir)`／`HybridFetcher`。
2. `logic/`：`AbstractCommand<T>`、`SearchBandCommand`、`RecommendCommand`、`Facade`（`@Service`，`distribute()` 呼叫 `command.execute()`），流程照 §4。單一種子讀取失敗不能讓整個搜尋失敗，改成加入 `warnings`。
3. `presentation/SearchController`：§7 三個 API。`k` 大於 `max-k` 時改成 `max-k`；`ApiExceptionHandler` 把 `InvalidQueryException` 轉成 400 JSON。
4. **不用等其他人**：其他模組還是空殼，Command 的單元測試一律用 Mockito（Spring Boot 測試套件已內含，可 mock final 類別）假造 QueryParser、CrawlService、RankingService 等物件。
5. **注意**：`WeightTable.defaults()`、`DecisionTree.defaultTree()` 目前會拋例外，若在啟動時呼叫會讓整個程式起不來。這兩個 `@Bean` 請加上 `@Lazy`，確保 `SkeletonSmokeTest` 在空殼狀態下仍然通過。

## 任務 3：部署（分支 `chore/a-deploy`，現在就能做）
依 `band-search/docs/plan/03-test-and-deploy.md` 寫 `Dockerfile`（多階段建置：temurin 21 JDK 建置 → JRE 執行），在本機 `docker build`、`docker run` 確認能開啟首頁，並寫出 Render 部署步驟。空殼狀態也能部署，之後每次合併進 main 會自動更新。

## 任務 4：整合測試（分支 `test/a-integration`，B、C、D 的模組合併後才做）
MockMvc 整合測試（`band.fetch-mode=fixture`、`band.fixture-dir=fixtures/golden`、`band.seeds=https://golden.test/`）：查詢 `演唱會 成名曲 曲風 樂團` 時，golden 根頁總分應為 25（自身 5 + 子頁 11 + 9）；空白查詢回 400；引號未成對回 400；`POST /api/recommend {"goal":"live"}` 回 `complete=false`。完成後把 `SkeletonSmokeTest` 中「回傳 501」的測試刪除。

## 共同規則
- 測試不可連網；不可把任何 API key 或密碼寫進程式碼或 commit。
- 每完成一個任務：列出你改了哪些檔案、我要怎麼在本機驗證（PowerShell 指令），並草擬 PR 描述（依 PR 模板）。
- 遇到合約沒寫清楚的地方，先停下來問我，不要自行修改簽章。
- 回覆與程式碼註解使用繁體中文；識別字使用英文。

---
