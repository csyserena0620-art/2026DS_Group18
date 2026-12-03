# 02 · 分工與時程

> 人選依計畫書成員順序先填，組內可直接對調；改了請同步更新本表與 `band-search/CONTRIBUTING.md` 的 reviewer 配對。

## 1. 五個角色

| 代號 | 角色 | 建議人選 | 負責範圍（只能改這些路徑） | 涵蓋的資料結構／設計模式 |
|---|---|---|---|---|
| **A** | 整合負責人 | 邱浚洋 | `pom.xml`、`Dockerfile`、`.github/`、`config/`、`model/`、`presentation/`、`logic/`、`application.properties`、整合測試 | Facade、Singleton、Command、三層架構 |
| **B** | 爬蟲與解析 | 詹曄循 | `crawler/`（FixtureFetcher、HybridFetcher 除外）、`resources/fixtures/README.md`（網址調查表） | Queue（CrawlQueue）、Stack（TagStack）、BFS |
| **C** | 查詢、計分與測試資料 | 李承杰 | `query/`、`crawler/FixtureFetcher`、`crawler/HybridFetcher`、`resources/fixtures/`（快照）、`test/resources/fixtures/golden/`、人工驗算表 | Ordered List（OrderedList） |
| **D** | 樹狀結構與排名 | 陳思妍 | `rank/`、`recommend/` | Tree（WebTree／WebNode、DecisionTree）、後序走訪、Priority Queue（RankHeap） |
| **E** | 前端介面 | 田宇嫀 | `static/` | Mediator、Singleton（ViewControl） |

每個人也負責自己模組的單元測試，以及期末報告中對應的段落。

> 分工依各角色預估的 AI 用量調整過：網頁快照（檔案大、最耗 token）從 B 移到 C，DecisionTree 從 E 移到 D，讓 B、E 不再明顯偏重。

## 2. 依賴關係

```
          ┌──────── A：skeleton（model + 所有類別的空殼）────────┐
          ▼                ▼                 ▼                 ▼
     B crawler     C query + fixture     D rank + recommend      E 前端
          │                │                 │                 │（先用 mock JSON）
          └────────────────┴──── A：SearchBandCommand / Controller 串接 ─┘
```

skeleton 已經在 main 上：所有類別、方法簽章與資料格式都先定好了，**每個人現在都能開始寫，不用等任何人**。需要別人的東西時，一律用「假的」代替：

| 角色 | 需要別人的什麼 | 先用什麼代替 | 唯一要等的事 |
|---|---|---|---|
| A | 所有模組 | Mockito 假物件 | 任務 4 整合測試（等 B、C、D 合併） |
| B | 無（HtmlFetcher 是自己的介面） | 測試用 `Map<網址, HTML>` 做假的 fetcher | 無 |
| C | 無 | 測試用 lambda 做假的 fetcher | 無（直接用瀏覽器存快照，不等 B 的調查表） |
| D | C 的計分器 | `text -> new ScoreDetail(5, Map.of())` | 無 |
| E | 整個後端 | `?mock=1` + `mock.js`（照合約 §7 的 JSON 範例） | 無（之後把 mock 關掉就接上真 API） |

這能成立的前提是**大家都不改合約**（`model/` 與 §6 的方法簽章）。真的需要改，先在群組講，開 `contract/` PR。

## 3. 時程（以週為單位，請自行填入日期）

| 週 | 里程碑 | A | B | C | D | E |
|---|---|---|---|---|---|---|
| W0 | skeleton 合併 | 建專案、model、空殼、CI | 測 20 個種子網址能否抓取 | 寫人工驗算表 | 讀 PriorityQueue 文件 | 畫介面草圖 |
| W1 | 各模組單元測試通過 | Facade、Command、Controller | CrawlQueue、TagStack、HTMLHandler | TextNormalizer、QueryParser、OrderedList、Scorer | WebNode、WebTree、RankHeap | 前端搜尋頁（mock） |
| W2 | **v0.1 Stage 1**：單頁計分 + Top-K | 串接 search 流程（maxDepth=0） | JsoupFetcher | golden 測試網頁、FixtureFetcher、fixture 快照 | RankingService | 接上真 API |
| W3 | **v0.2 Stage 2**：階層排名 | 整合測試 | Crawler BFS、CrawlService 快取 | HybridFetcher、協助驗算階層分數 | WebTreeBuilder、DecisionTree | 子頁連結、命中詞顯示 |
| W4 | **v0.3 Stage 3**：推薦 | `/api/recommend`、例外處理 | 爬蟲邊界測試 | 邊界測試 | 邊界測試 | 探索面板 |
| W5 | **v1.0** 部署與報告 | Docker、Render、發版 | 現場網站煙霧測試 | 驗收表 | 驗收表 | UI 修飾、操作說明 |

## 4. 每週同步

- 每週一次 15 分鐘會議：每人說「完成什麼／卡在哪／這週要合併哪個 PR」。
- 卡住超過一天就在群組說，不要等到會議。
- 合約（`01-architecture.md` 的簽章）需要改時，先在群組提，再由提出者開 `contract/` PR。
