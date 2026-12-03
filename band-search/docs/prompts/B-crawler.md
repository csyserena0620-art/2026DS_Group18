# Prompt B · 爬蟲與解析

使用方式：A 的 skeleton PR 合併後，在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），整段貼上 `---` 之間的內容。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。建議依任務 0 → 3 分次送出，每個任務一個 PR。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做「樂團資訊搜尋引擎」（Spring Boot 4.1.1、Java 21、Maven、jsoup）。專案在 `band-search/`，介面合約在 `band-search/docs/plan/01-architecture.md`，分支規則在 `band-search/CONTRIBUTING.md`。

我是角色 B，負責 `com.group18.band.crawler` 套件與 `src/main/resources/fixtures/`。這個套件是**純 Java**，不可使用 Spring 註解。類別空殼已經存在，請依 §6.1 的簽章填入實作，**不可更改公開簽章**，也不可修改其他套件。

## 任務 0：種子網址可行性調查（不寫產品程式，分支 `docs/b-seed-survey`）
寫一個 `src/test/java/.../crawler/SeedProbe.java`（加上 `@Disabled`，只在本機手動執行），用 jsoup 逐一讀取 `application.properties` 的 20 個種子網址，記錄：HTTP 狀態、正文字數、是否需要 JavaScript 才有內容、robots.txt 是否允許。把結果整理成 `src/main/resources/fixtures/README.md` 表格，並建議哪些網址保留、改用快照或剔除。

## 任務 1：資料結構（分支 `feat/b-queue-stack`）
1. `CrawlQueue`：自行用單向鏈結串列實作（head／tail 指標），`dequeue()` 在空佇列時拋 `NoSuchElementException`。
2. `TagStack`：自行用陣列（自動擴容）或鏈結串列實作，**不可**使用 `java.util.Stack`／`ArrayDeque`。`isValid(rawHtml)` 用正規表示式抓出開始／結束標籤，忽略 void 元素（area、base、br、col、embed、hr、img、input、link、meta、source、track、wbr）、自閉合標籤、註解與 `<!DOCTYPE>`；標籤名稱不分大小寫。
3. 單元測試：空佇列、FIFO 順序、大量資料（10,000 筆）；巢狀正確、交錯錯誤（`<b><i></b></i>`）、只有開始標籤、void 元素。

## 任務 2：HTMLHandler 與 Fetcher（分支 `feat/b-html-handler`）
1. `UrlNormalizer`：規則照合約 §6.1，寫足測試（大小寫 host、`#fragment`、`:443`、結尾 `/`、`mailto:`、`javascript:`、相對網址回傳 null）。
2. `HTMLHandler.parseTags(url, html)`：用 jsoup 解析後，先移除 script、style、noscript、template，再**用 TagStack 迭代式（非遞迴）深度優先走訪 DOM** 收集文字節點，空白壓成單一空格。`title` 取 `<title>`。`links` 取所有 `a[href]` 的 `abs:href`，經 `UrlNormalizer` 後去重、保留出現順序。
3. `getSubLinks(page, rootHost, sameHostOnly)`：排除 null、副檔名為 pdf、jpg、jpeg、png、gif、zip、mp3、mp4 的網址，`sameHostOnly` 時只保留同 host。
4. `JsoupFetcher`：設定 timeout、userAgent、`followRedirects(true)`，非 2xx 或非 HTML 內容拋 `FetchException`。
5. `FixtureFetcher`：讀 classpath `<dir>/index.json`（`{ "正規化網址": "檔名.html" }`），找不到拋 `FetchException`。
6. `HybridFetcher`：primary 失敗時改用 fallback，兩者都失敗才拋例外。
7. 依任務 0 的結論，為可用的種子網址各存一份 HTML 快照到 `fixtures/`，更新 `index.json`。
8. 測試用 `src/test/resources` 內手寫的小 HTML，**不可連網**。

## 任務 3：Crawler 與 CrawlService（分支 `feat/b-crawler`）
1. `Crawler.crawl(rootUrl)`：以 `CrawlQueue` 做 BFS。佇列中的元素需能還原 parentUrl 與 depth（可用 `Map<String, …>` 另外記錄）。網址在**加入佇列時**就放進 visited 集合，同一網址只出現一次，第一次發現它的頁面就是父頁。`depth < maxDepth` 才展開子連結；已收集頁數達 `maxPagesPerRoot` 就停止。每次 fetch 之間 `Thread.sleep(delayMs)`。讀取失敗的網址放進 `failedUrls`，繼續處理其他網址。輸出的 `pages` 必須是 BFS 順序（父頁在子頁之前）。
2. `CrawlService`：用 `ConcurrentHashMap` 快取 `CrawlResult`，並記錄取得時間，超過 TTL 就重新爬。
3. 測試用假的 `HtmlFetcher`（`Map<String, String>`）建立：循環連結 A→B→A、多個父頁指向同一子頁、深度限制、頁數限制、根頁失敗、子頁失敗。

## 共同規則
- 測試不可連網（任務 0 的 probe 除外，而且要 `@Disabled`）。
- 遵守 robots.txt，爬蟲間隔不可低於 `delay-ms`。
- 每完成一個任務：列出改了哪些檔案、`.\mvnw.cmd test -Dtest=類別名` 驗證指令，並依 PR 模板草擬 PR 描述（說明用到的資料結構與時間複雜度）。
- 合約沒寫清楚就先問我，不可自行修改簽章。
- 回覆與註解使用繁體中文；識別字使用英文。

---
