# Prompt C · 查詢解析與計分

使用方式：A 的 skeleton PR 合併後，在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），整段貼上 `---` 之間的內容。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。任務 0 可以在 skeleton 合併前先做。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做「樂團資訊搜尋引擎」（Spring Boot 4.1.1、Java 21、Maven）。專案在 `band-search/`，介面合約在 `band-search/docs/plan/01-architecture.md`，分支規則在 `band-search/CONTRIBUTING.md`。

我是角色 C，負責 `com.group18.band.query` 套件、`crawler/FixtureFetcher.java`、`crawler/HybridFetcher.java`、`src/main/resources/fixtures/`（網頁快照，`README.md` 調查表除外）、`src/test/resources/fixtures/golden/` 與人工驗算表。這些都是**純 Java**，不可使用 Spring 註解。類別空殼已存在，請依 §6.1、§6.2 的簽章實作，**不可更改公開簽章**，也不可修改其他類別（`crawler/` 的其他類別屬於 B）。

## 任務 0：人工驗算表（分支 `docs/c-golden-sheet`）
建立 `band-search/docs/plan/golden-cases.md`，列出 8～10 個可以手算的案例，每個案例寫出輸入、預期關鍵字清單（含權重與順序）、預期分數。必須包含：
- 計畫書的表格：A 頁（演唱會 2、成名曲 1、曲風 0、樂團 3）= 11，B 頁（1、0、2、2）= 9。
- 母頁自身 5 分 + 子頁 11 + 9 = 25。
- 引號詞組 `"落日飛車 演唱會"`、全形引號 `“落日飛車 演唱會”`。
- 重疊字串：在「演唱會演唱會唱會」中找「唱會」應為 3 次；在「aaaa」中找「aa」應為 2 次（不重疊）。
- 英文大小寫：`Sunset` 與 `sunset` 視為同一個關鍵字。
- 重複關鍵字合併：`演唱會 演唱會 樂團` 只剩 2 個關鍵字。

## 任務 1：查詢解析（分支 `feat/c-query-parser`）
1. `TextNormalizer.normalize`：`Normalizer.Form.NFKC` → `toLowerCase(Locale.ROOT)` → `\s+` 換成單一空格 → trim。
2. `WeightTable.defaults()`：演唱會 3、成名曲 2、曲風 2、樂團 1，其他詞回傳 1。
3. `OrderedList`：**自行實作單向鏈結串列**（內部 `Node { Keyword data; Node next; }`），**不可**用 `ArrayList` 排序代替。`add` 時線性找插入位置：weight 遞減、同權重依 text 遞增；text 已存在就忽略。`outputScore(hits)` 格式依合約。
4. `QueryParser.parse`：先 normalize 整段輸入，再逐字元掃描：`"` 或 `“`／`”` 切換引號狀態，引號外的空白當分隔符，引號內保留空白；結束時仍在引號內 → `InvalidQueryException("引號未成對")`；空輸入 → `"請輸入關鍵字"`；超過 10 個關鍵字或單一關鍵字超過 50 字也拋例外。空詞組 `""` 直接略過。每個詞套用 `WeightTable` 後加入 `OrderedList`。
5. 單元測試涵蓋任務 0 所有與解析有關的案例，以及：前後空白、多個空白、只有引號 `""`、`null`。

## 任務 2：計分（分支 `feat/c-scorer`）
1. `KeywordCounter.countNonOverlapping`：`indexOf` 迴圈，找到後從 `index + keyword.length()` 繼續。
2. `Scorer.score`：bodyText 先 normalize，對每個關鍵字計次，`score = Σ count × weight`，`hits` 只放次數 > 0 的關鍵字（用 `LinkedHashMap`，順序與 keywords 相同）。
3. 單元測試：任務 0 的 A 頁 = 11、B 頁 = 9；沒有命中 = 0 且 hits 為空；詞組命中。

## 任務 3：Golden 測試網頁（分支 `test/c-golden-fixtures`）
在 `src/test/resources/fixtures/golden/` 手寫 3 個小 HTML 和 `index.json`：根頁 `https://golden.test/`（正文命中可算出 5 分，並連到兩個子頁）、`https://golden.test/a`（= 11 分）、`https://golden.test/b`（= 9 分）。網頁內放一段 `<script>` 和 `<style>`，裡面也寫關鍵字，用來確認這些內容**不會**被計分。在 `golden-cases.md` 註明每頁預期分數，A 的整合測試會用到。

## 任務 4：快照讀取器與網頁快照（分支 `feat/c-fixture-fetcher`）
1. `FixtureFetcher(classpathDir)`：讀 classpath `<dir>/index.json`（`{ "正規化網址": "檔名.html" }`，可用 Spring Boot 內含的 Jackson 解析），再讀對應的 HTML 檔（UTF-8）；網址不在 index 或檔案不存在時拋 `FetchException`。
2. `HybridFetcher(primary, fallback)`：先呼叫 primary，拋 `FetchException` 時改用 fallback；兩者都失敗才拋例外（訊息包含兩邊的原因）。
3. 單元測試用 `src/test/resources/fixtures/unit/` 內 2～3 個很小的 HTML；HybridFetcher 用兩個假的 `HtmlFetcher`（lambda）測試，**不可連網**。
4. **不用等 B**：直接把 20 個種子網址全部**在自己的瀏覽器**開啟、等內容載入完，再存成 HTML（Chrome：右鍵「另存新檔」→「網頁，僅 HTML」；若存下來沒有內容，改用開發者工具 Elements 面板對 `<html>` 按右鍵「Copy outerHTML」貼進檔案，這樣連 JavaScript 動態載入的內容也會保留）。打不開或需要登入的網站跳過，記在 `index.json` 旁的 `snapshots.md`。檔案放到 `src/main/resources/fixtures/`，檔名用英文（例如 `wiki-sunset-rollercoaster.html`），並更新 `index.json`。網址要先經過 `UrlNormalizer.normalize` 的規則（小寫 host、移除 #fragment）。
5. **省 token**：不要叫 AI 打開或貼出整份快照 HTML，只讓它讀 `index.json` 或用指令看檔案大小。單一快照超過 1 MB 時，請手動刪掉 `<script>`、`<style>` 區塊再存。

## 共同規則
- 測試不可連網。
- 每完成一個任務：列出改了哪些檔案、`.\mvnw.cmd test -Dtest=類別名` 驗證指令，並依 PR 模板草擬 PR 描述（附 OrderedList 插入的時間複雜度 O(m²) 說明）。
- 合約沒寫清楚就先問我，不可自行修改簽章。
- 回覆與註解使用繁體中文；識別字使用英文。

---
