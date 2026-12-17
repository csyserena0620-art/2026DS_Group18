# 01 · 可執行系統架構（介面合約）

> 本文件是全組共用的**合約**。所有人（以及所有人的 AI）都以這裡的套件、類別名稱與方法簽章為準。
> 要修改本文件的任何簽章，必須另開 `contract/...` 分支的 PR，並經 A 與受影響模組負責人同意（見 [CONTRIBUTING.md](../../CONTRIBUTING.md)）。

## 1. 技術選型

| 項目 | 決定 | 理由 |
|---|---|---|
| 語言／框架 | Java 21、Spring Boot 4.1.1、Maven Wrapper | 沿用 HW8 已能執行的環境，不需重新學 |
| HTML 解析 | jsoup（Maven Central 最新穩定版） | 計畫書 §伍-二 指定；能處理不合法 HTML、轉換絕對網址 |
| 前端 | `src/main/resources/static/` 內的 HTML + CSS + 原生 JavaScript | 不需建置工具，Spring Boot 直接提供 |
| 測試 | JUnit 5（spring-boot-starter-webmvc-test 內含） | CI 中**禁止連網**，一律用 fixture 或假資料 |
| 部署 | Dockerfile → Render（或任何能跑 Docker 的主機） | 見 [03-test-and-deploy.md](03-test-and-deploy.md) |

專案位置：repo 根目錄下的 `band-search/`，期末專案的文件與程式碼全部放在這裡，與 `HW8_group18/` 完全分開（唯一例外：GitHub 規定 `.github/` 必須放在 repo 根目錄）。根套件：`com.group18.band`。

## 2. 與計畫書的對應調整

| 計畫書內容 | 實作方式 | 原因 |
|---|---|---|
| UI / Mediator / ViewControl（Presentation） | 前端 JS：`ui.js`、`mediator.js`、`viewControl.js`；後端 `SearchController` 提供 REST API | 網頁版介面，Mediator 與 ViewControl 改在瀏覽器端實作，仍保留同一個模式 |
| Facade 的 Singleton | Spring `@Service`（預設 singleton scope），由容器保證只有一個實體 | 手寫 `getInstance()` 會與 Spring 依賴注入衝突；書面報告需說明這一點 |
| 每次查詢都重新爬網頁 | **爬取結果快取**（`CrawlService`），每次查詢只重新**計分與排名** | 15 個根頁 × 15 子頁逐一連線一次要數分鐘；計畫書要求的「每次查詢重算 sum」仍成立 |
| 動態載入網站 | `fetch-mode` 三種模式：`live`／`fixture`／`hybrid` | 部分種子網站 jsoup 讀不到內容，fixture 快照讓測試與展示可重現 |

## 3. 套件結構與負責人

```
band-search/
├─ README.md、CONTRIBUTING.md、docs/        (全員)  ← 規劃文件與 AI prompt
├─ pom.xml                                   (A)
├─ Dockerfile                                (A)
├─ src/main/java/com/group18/band/
│  ├─ BandSearchApplication.java             (A)
│  ├─ config/      AppConfig, BandProperties (A)  ← 唯一負責組裝 Bean 的地方
│  ├─ model/       共用 record（DTO）         (A)  ← 合約，凍結
│  ├─ presentation/ SearchController, ApiExceptionHandler           (A)
│  ├─ logic/       Facade, AbstractCommand, SearchBandCommand, RecommendCommand (A)
│  ├─ crawler/     HtmlFetcher, JsoupFetcher, FetchException, HTMLHandler,
│  │               TagStack, CrawlQueue, UrlNormalizer, CrawlConfig,
│  │               Crawler, CrawlService                              (B)
│  │               FixtureFetcher, HybridFetcher                      (C)
│  ├─ query/       TextNormalizer, QueryParser, InvalidQueryException,
│  │               WeightTable, OrderedList, KeywordCounter, Scorer (C)
│  ├─ rank/        WebNode, WebTree, WebTreeBuilder, RankHeap, RankingService (D)
│  └─ recommend/   DecisionNode, DecisionTree                        (D)
├─ src/main/resources/
│  ├─ application.properties                 (A)
│  ├─ fixtures/    index.json + *.html 快照   (C；B 的調查表 README.md 決定要存哪些)
│  └─ static/      index.html, css/, js/      (E)
└─ src/test/
   ├─ java/com/group18/band/...  與 main 相同套件，各自負責自己的測試
   └─ resources/fixtures/golden/  人工可驗算的測試網頁 (C)
```

**規則**：只有 `config/`、`presentation/`、`logic/` 可以使用 Spring 註解。`crawler/`、`query/`、`rank/`、`recommend/` 都是純 Java 類別，用建構子傳入相依物件，方便單元測試。

### 三層架構對照

| 計畫書分層 | 本專案位置 |
|---|---|
| Presentation Layer | `static/js/*`（UI、Mediator、ViewControl）+ `presentation/` |
| Business Logic Layer | `logic/`（Facade、Commands）+ `crawler/HTMLHandler` |
| Business Object Layer | `crawler/`（CrawlQueue、TagStack）、`query/`（OrderedList）、`rank/`（WebTree、WebNode、RankHeap）、`recommend/`（DecisionTree） |

## 4. 執行流程

### 4.1 搜尋（SearchBandCommand）

```
瀏覽器 ui.js ──Mediator──▶ viewControl.js ──GET /api/search?q=...&k=10──▶ SearchController
  ▶ Facade.search(q, k) ▶ distribute(new SearchBandCommand(...)) ▶ execute():
     1. QueryParser.parse(q)                       → ParsedQuery（OrderedList 排序、去重、套權重）
          └ QuerySegmenter：沒打空格的詞用 TermTrie 最長匹配切開（落日飛車演唱會 → 落日飛車、演唱會），加引號的不切
     2. CrawlService.getOrCrawlAll(seeds) → List<CrawlResult>（BFS + CrawlQueue，已快取；不同網站同時爬，同一網站一次一頁並保持間隔，
        最多等 band.crawl.search-wait-ms，沒爬完的在背景繼續）
     3. WebTreeBuilder.build(crawlResult)          → 每個種子一棵 WebTree（每次查詢都新建，不共用可變狀態）
     4. RankingService.score(trees, (title, text) -> scorer.score(title, text, keywords))，再 IntentRanker.rerank(..., k)
          ├ WebTree.postOrderTraverse：先算子節點，再 WebNode.calculateSum()
          ├ 總分為 0 的根頁排除
          ├ 每頁乘上意圖倍數（只看這一頁，不需要先排序）
          └ RankHeap（容量 K 的 Min-Heap）→ getTopK()，O(R log K)
     5. 組成 SearchResult（含 warnings：讀取失敗的網址數）
     6. SpellingAdvisor.suggest(q)                → suggestedQuery（只提示，不改變上面的結果）
          ├ SpellingCorrector：實體（樂團名等）和已知名稱（別名字典＋band-names.txt）逐一比編輯距離
          │   門檻：1 個字不修正；2～3 個字最多錯 1 個字；4 個字以上最多錯 2 個字；最接近的不只一個就不建議
          └ 字典給不出建議、而且有字典外的實體時，才問維基百科搜尋的 searchinfo.suggestion
              （band.related.spelling-suggest=false 時不問；差異超過門檻或與原查詢相同時不採用）
```

### 4.2 探索推薦（RecommendCommand）

```
ui.js 探索面板 ─▶ viewControl.js ─POST /api/recommend─▶ SearchController ▶ Facade.recommend(req)
  ▶ distribute(new RecommendCommand(req, decisionTree)) ▶ DecisionTree.evaluate(req) → Recommendation
  ▶ 前端顯示建議；使用者按「用這組關鍵字搜尋」→ 走 4.1 流程
```

## 5. 共用資料模型（`model/`，A 負責，凍結）

```java
package com.group18.band.model;

/** text 已正規化（見 TextNormalizer）；weight ≥ 1 */
public record Keyword(String text, int weight) {}

/** keywords 已依 OrderedList 規則排序（weight 由大到小，同權重依 text 字典序），且無重複 */
public record ParsedQuery(String raw, List<Keyword> keywords) {}

/** HTMLHandler 的輸出。bodyText 不含 script/style/noscript，空白已壓成單一空格；links 為已正規化的絕對網址 */
public record PageContent(String url, String title, String bodyText, List<String> links) {}

/** parentUrl == null 表示根頁；depth 根頁為 0 */
public record CrawledPage(String url, String parentUrl, int depth, PageContent content) {}

/** pages 依 BFS 順序排列，保證父頁一定出現在子頁之前；根頁讀取失敗時 pages 為空 */
public record CrawlResult(String rootUrl, List<CrawledPage> pages, List<String> failedUrls) {}

/** hits：關鍵字 text → 出現次數（只放次數 > 0 的關鍵字） */
public record ScoreDetail(double score, Map<String, Integer> hits) {}

public record ChildLink(String url, String title, double totalScore) {}

/**
 * hits 為整棵子樹的命中次數加總；topChildren 最多 3 筆、總分 > 0、依總分遞減。
 * baseScore 為套用意圖倍率前的總分，totalScore = baseScore × 倍率；另有 7 個參數（無倍率）的建構子。
 */
public record RankedPage(int rank, String url, String title, double totalScore, double ownScore,
                         Map<String, Integer> hits, List<ChildLink> topChildren, double baseScore) {}

/**
 * extraSources：外部搜尋另外加入的候選網址（沒有時為空清單）。
 * suggestedQuery：樂團名疑似拼錯時建議的查詢（例如「落日飛車 演唱會」），只提示、不影響這次的 results（唸起來差不多的會直接修正，此欄為 null）；
 * 沒有建議時為 null。另有 4 個參數（無 extraSources、無建議）與 5 個參數（無建議）的建構子。
 */
public record SearchResult(String query, List<Keyword> keywords, List<RankedPage> results, List<String> warnings,
                           List<String> extraSources, String suggestedQuery) {}

/** goal：live｜works｜style；taiwanOnly 只在 goal=live 時需要；genre、band 可為 null */
public record RecommendRequest(String goal, Boolean taiwanOnly, String genre, String band) {}

/** complete=false 時 missing 列出缺少的欄位名稱（goal、taiwanOnly），其餘欄位為空 */
public record Recommendation(boolean complete, List<String> missing, List<String> suggestedKeywords,
                             String suggestedQuery, String explanation) {}
```

## 6. 各模組公開介面

### 6.1 crawler（B；FixtureFetcher、HybridFetcher 為 C）

```java
public interface HtmlFetcher { String fetch(String url) throws FetchException; }
public class FetchException extends Exception { /* message + cause */ }

public final class JsoupFetcher implements HtmlFetcher { JsoupFetcher(int timeoutMs, String userAgent) }
public final class FixtureFetcher implements HtmlFetcher { FixtureFetcher(String classpathDir) } // 讀 <dir>/index.json：{ "正規化網址": "檔名.html" }
public final class HybridFetcher implements HtmlFetcher { HybridFetcher(HtmlFetcher primary, HtmlFetcher fallback) } // live 失敗改用 fixture

public final class UrlNormalizer {
    /** scheme/host 轉小寫、移除 #fragment、移除預設 port、非根路徑移除結尾 /；非 http(s) 或格式錯誤回傳 null */
    public static String normalize(String url);
    public static String host(String normalizedUrl);
}

public final class TagStack {            // 自行實作（陣列或鏈結），不可直接包 java.util.Stack
    void push(String tag); String pop(); String peek(); boolean isEmpty(); int size();
    /** 檢查一段原始 HTML 的開始／結束標籤是否成對（忽略 void 元素如 br、img、meta） */
    static boolean isValid(String rawHtml);
}

public final class CrawlQueue {          // 自行實作鏈結串列佇列
    void enqueue(String url); String dequeue(); boolean isEmpty(); int size();
}

public final class HTMLHandler {
    HTMLHandler(HtmlFetcher fetcher);
    String getHTML(String url) throws FetchException;          // 委派給 fetcher
    PageContent parseTags(String url, String html);            // 用 TagStack 迭代走訪 jsoup DOM 擷取正文
    List<String> getSubLinks(PageContent page, String rootHost, boolean sameHostOnly); // 過濾後的子連結
}

public record CrawlConfig(int maxDepth, int maxPagesPerRoot, long delayMs, boolean sameHostOnly) {}

public final class Crawler {
    Crawler(HTMLHandler handler, CrawlConfig config);
    CrawlResult crawl(String rootUrl);                         // BFS，使用 CrawlQueue 與 visited 集合
}

public final class CrawlService {
    CrawlService(Crawler crawler, Duration cacheTtl);
    CrawlResult getOrCrawl(String rootUrl);                    // 執行緒安全的記憶體快取
    List<CrawlResult> getOrCrawlAll(List<String> rootUrls);    // 同時爬，有時間上限，先回傳已讀到的部分
    void preload(List<String> rootUrls);                       // live／hybrid 啟動時在背景先爬
    void clear();
}
```

### 6.2 query（C）

```java
public final class TextNormalizer {
    /** NFKC → 英文轉小寫(Locale.ROOT) → 連續空白壓成一個空格 → trim；null 回傳 "" */
    public static String normalize(String s);
}

public class InvalidQueryException extends RuntimeException { InvalidQueryException(String message) }

public final class WeightTable {
    public static WeightTable defaults();                      // 演唱會 3、成名曲 2、曲風 2、樂團 1
    public int weightOf(String normalizedText);                // 不在表內回傳 3（樂團名等）
}

public final class OrderedList {          // 自行實作單向鏈結串列
    public void add(Keyword k);           // 依 weight 遞減、同權重依 text 遞增插入；text 重複則忽略
    public int size();
    public List<Keyword> toList();
    /** 例如 "演唱會 ×2 ×3 = 6\n樂團 ×3 ×1 = 3\n合計 9"，供除錯與報告用 */
    public String outputScore(Map<String, Integer> hits);
}

public final class QueryParser {
    QueryParser(WeightTable weights);
    /** 空白分隔；"..."、“...” 內視為一個詞組；先 normalize 再切詞。
     *  例外：空白輸入、引號未成對、超過 10 個關鍵字、單一關鍵字超過 50 字 */
    public ParsedQuery parse(String raw) throws InvalidQueryException;
}

public final class KeywordCounter {
    /** 不重疊出現次數：找到後從 index + keyword.length() 繼續找；keyword 為空回傳 0。
     *  英數字只算完整單字（band 不算 husband），中文為子字串 */
    public static int countNonOverlapping(String text, String keyword);
}

public final class Scorer {
    /** B(p) = Σ min(Count(p, qᵢ), 5) × wᵢ；bodyText 先經 TextNormalizer；hits 為原始次數 */
    public ScoreDetail score(String bodyText, List<Keyword> keywords);
    /** 同上，再加標題加分：不在權重表的詞出現在標題時加一次 2 × wᵢ */
    public ScoreDetail score(String title, String bodyText, List<Keyword> keywords);
}
```

### 6.3 rank（D）

```java
public final class WebNode {
    WebNode(String url, String title, String bodyText);
    void addChild(WebNode child);
    void setOwnScore(ScoreDetail d);       // 寫入 ownScore、ownHits
    void calculateSum();                   // sum = ownScore + 0.5 × 子頁貢獻（有上限，見 golden-cases.md）；totalHits 同樣合併子節點；
                                           // countedInParent = false 的子節點（本身是種子）不加分也不加命中
    // getters：url, title, bodyText, children, ownScore, ownHits, sum, totalHits
}

public final class WebTree {
    WebTree(WebNode root);
    WebNode root(); int size();
    void postOrderTraverse(Consumer<WebNode> visit);
    /** 後序走訪：每個節點先 setOwnScore(scorer.score(title, bodyText))，再 calculateSum() */
    void applyScores(PageScorer scorer);
}

public final class WebTreeBuilder {
    /** 依 pages 的 BFS 順序建樹；parentUrl 找不到時掛在根節點；pages 為空回傳 null */
    WebTree build(CrawlResult result);
}

public final class RankHeap<T> {         // 內部使用 java.util.PriorityQueue（計畫書指定）
    RankHeap(int k, Comparator<? super T> bestFirst);
    static RankHeap<WebNode> forNodes(int k); // 總分遞減，同分時 url 字典序遞增
    void insert(T item);                 // 未滿直接加入；已滿且優於堆頂才替換；k ≤ 0 時不保留任何東西
    List<T> getTopK();                   // 依序 poll 後反轉：名次由前到後
}

public final class RankingService {
    List<RankedPage> rank(List<WebTree> trees, PageScorer scorer, int k);
    List<RankedPage> score(List<WebTree> trees, PageScorer scorer); // 只計分不排名，給 IntentRanker 調整後再取前 K 名
}
```

### 6.4 recommend（D）

```java
public final class DecisionNode {
    static DecisionNode question(String key, Map<String, DecisionNode> branches); // key: goal / taiwanOnly
    static DecisionNode leaf(List<String> keywords, String explanation);
}

public final class DecisionTree {
    static DecisionTree defaultTree();     // 高度 h = 2
    Recommendation evaluate(RecommendRequest ans);
}
```

決策規則（計畫書 §伍-五）：

| goal | 追問 | 建議關鍵字 |
|---|---|---|
| `live` 追蹤展演 | `taiwanOnly` 必填 | `演唱會`；`taiwanOnly=true` 再加 `台灣` |
| `works` 認識代表作 | 無 | `成名曲` |
| `style` 了解曲風 | 無 | `曲風`；有 `genre` 時再加入 |

`suggestedQuery` = band ＋ 建議關鍵字，以空白連接；band 或曲風含空白時加上 `"..."`。

### 6.5 logic（A）

```java
public abstract class AbstractCommand<T> { public abstract T execute(); }
public final class SearchBandCommand extends AbstractCommand<SearchResult> { ... }
public final class RecommendCommand extends AbstractCommand<Recommendation> { ... }

@Service public class Facade {
    public <T> T distribute(AbstractCommand<T> command);
    public SearchResult search(String q, int k);
    public Recommendation recommend(RecommendRequest req);
}
```

## 7. REST API

| 方法 | 路徑 | 參數 | 回應 |
|---|---|---|---|
| GET | `/api/search` | `q`（必填）、`k`（預設 10，上限 50） | `SearchResult` |
| POST | `/api/recommend` | JSON `RecommendRequest` | `Recommendation` |
| GET | `/api/sources` | — | `["https://...", ...]` 種子網址清單 |

錯誤回應（HTTP 400）：`{"error": "INVALID_QUERY", "message": "引號未成對"}`

`GET /api/search?q=落日飛車 演唱會&k=2` 回應範例（前端 mock 以此為準）：

```json
{
  "query": "落日飛車 演唱會",
  "keywords": [{"text": "演唱會", "weight": 3}, {"text": "落日飛車", "weight": 1}],
  "results": [
    {
      "rank": 1,
      "url": "https://zh.wikipedia.org/zh-tw/落日飛車",
      "title": "落日飛車 - 維基百科",
      "totalScore": 15.75,
      "baseScore": 10.5,
      "ownScore": 5.0,
      "hits": {"演唱會": 6, "落日飛車": 7},
      "topChildren": [{"url": "https://zh.wikipedia.org/zh-tw/xxx", "title": "某子頁", "totalScore": 11.0}]
    }
  ],
  "warnings": ["有 2 個網頁無法讀取，結果可能不完整"],
  "extraSources": [],
  "suggestedQuery": null
}
```

拼錯樂團名時分兩種情況：

- 唸起來差不多（同音、聲調不同、ㄓㄗ／ㄣㄥ 等相近音，或直接打拼音），例如 `q=落日非車 演唱會`：直接用「落日飛車 演唱會」搜尋，
  `keywords` 與 `results` 是修正後的，`query` 仍是原輸入，並在 `warnings` 說明；`suggestedQuery` 為 null。
  查詢加了雙引號、或原本的字真的出現在指定網頁時不自動修正。
- 沒有把握（例如 `q=五月雪`）：結果照原查詢排名，另外附上 `"suggestedQuery": "五月天"`，
前端在結果上方顯示「你是不是要找：落日飛車 演唱會」，點了就用建議的查詢重新搜尋。

## 8. 設定檔（`application.properties`）

```properties
server.port=${PORT:8080}
# live | fixture | hybrid（可用環境變數 BAND_FETCHMODE 覆寫）。注意：properties 不支援行尾註解
band.fetch-mode=fixture
# FixtureFetcher 讀取的 classpath 目錄；整合測試改成 fixtures/golden
band.fixture-dir=fixtures
# 計畫書 A–T 原有 20 個，2026-12-09 移除 5 個失效網址後為 15 個，逗號分隔；中文網址保留百分比編碼（完整清單見 docs/prompts/A-integration.md）
band.seeds=https://blow.streetvoice.com/,https://zh.wikipedia.org/zh-tw/%E8%90%BD%E6%97%A5%E9%A3%9B%E8%BB%8A
band.crawl.max-depth=1
band.crawl.max-pages-per-root=15
band.crawl.timeout-ms=5000
band.crawl.delay-ms=300
band.crawl.same-host-only=true
band.crawl.cache-ttl-minutes=30
band.crawl.user-agent=Group18-BandSearch/1.0 (course project)
band.search.default-k=10
band.search.max-k=50
```

## 9. 已知限制（寫進報告）

- 部分種子網站以 JavaScript 動態載入或阻擋爬蟲，jsoup 拿不到內容；B 會逐一測試並記錄在 `fixtures/README.md`，C 再依此為讀不到的網站存快照或剔除。
- 只計算字面詞頻；查詢只在切得出已知名稱或明確詞尾時斷詞，網頁正文不斷詞；長頁面與子頁多的根頁容易高分，因此結果一定要顯示命中詞。
- 爬取需遵守各網站 robots.txt，維持低頻率（`delay-ms`）。第三方網頁快照僅供課程測試；若 repo 公開，只保留測試必要的頁面。
