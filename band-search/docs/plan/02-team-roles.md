# 02 · 分工與時程

> 人選依計畫書成員順序先填，組內可直接對調；改了請同步更新本表與 `band-search/CONTRIBUTING.md` 的 reviewer 配對。

## 1. 五個角色

| 代號 | 角色 | 建議人選 | 負責範圍（只能改這些路徑） | 涵蓋的資料結構／設計模式 |
|---|---|---|---|---|
| **A** | 整合負責人 | 邱浚洋 | `pom.xml`、`Dockerfile`、`.github/`、`config/`、`model/`、`presentation/`、`logic/`、`application.properties`、整合測試 | Facade、Singleton、Command、三層架構 |
| **B** | 爬蟲與解析 | 詹曄循 | `crawler/`、`resources/fixtures/` | Queue（CrawlQueue）、Stack（TagStack）、BFS |
| **C** | 查詢解析與計分 | 李承杰 | `query/`、`test/resources/fixtures/golden/`、人工驗算表 | Ordered List（OrderedList） |
| **D** | 階層與排名 | 陳思妍 | `rank/` | Tree（WebTree／WebNode）、後序走訪、Priority Queue（RankHeap） |
| **E** | 前端與推薦 | 田宇嫀 | `static/`、`recommend/` | Tree（DecisionTree）、Mediator |

每個人也負責自己模組的單元測試，以及期末報告中對應的段落。

## 2. 依賴關係

```
          ┌──────── A：skeleton（model + 所有類別的空殼）────────┐
          ▼                ▼                 ▼                 ▼
     B crawler         C query           D rank          E recommend + 前端
          │                │                 │                 │（先用 mock JSON）
          └────────────────┴──── A：SearchBandCommand / Controller 串接 ─┘
```

- **A 的第一個 PR（skeleton）合併前，其他人不要開始寫程式**，可以先讀文件、研究 jsoup、畫前端草圖。
- skeleton 內每個方法先 `throw new UnsupportedOperationException("TODO(B)")`，整個專案從第一天就能編譯。
- D 不需要等 C：測試時用 lambda 假裝計分器（`text -> new ScoreDetail(5, Map.of())`）。
- E 不需要等後端：前端用 `01-architecture.md` §7 的 JSON 範例做 mock。

## 3. 時程（以週為單位，請自行填入日期）

| 週 | 里程碑 | A | B | C | D | E |
|---|---|---|---|---|---|---|
| W0 | skeleton 合併 | 建專案、model、空殼、CI | 測 20 個種子網址能否抓取 | 寫人工驗算表 | 讀 PriorityQueue 文件 | 畫介面草圖 |
| W1 | 各模組單元測試通過 | Facade、Command、Controller | CrawlQueue、TagStack、HTMLHandler、FixtureFetcher | TextNormalizer、QueryParser、OrderedList、Scorer | WebNode、WebTree、RankHeap | 前端搜尋頁（mock） |
| W2 | **v0.1 Stage 1**：單頁計分 + Top-K | 串接 search 流程（maxDepth=0） | JsoupFetcher、fixture 快照 | golden 測試網頁 | RankingService | 接上真 API |
| W3 | **v0.2 Stage 2**：階層排名 | 整合測試 | Crawler BFS、CrawlService 快取 | 協助驗算階層分數 | WebTreeBuilder、子頁顯示資料 | 子頁連結、命中詞顯示 |
| W4 | **v0.3 Stage 3**：推薦 | `/api/recommend`、例外處理 | HybridFetcher | 邊界測試 | 邊界測試 | DecisionTree、探索面板 |
| W5 | **v1.0** 部署與報告 | Docker、Render、發版 | 現場網站煙霧測試 | 驗收表 | 驗收表 | UI 修飾、操作說明 |

## 4. 每週同步

- 每週一次 15 分鐘會議：每人說「完成什麼／卡在哪／這週要合併哪個 PR」。
- 卡住超過一天就在群組說，不要等到會議。
- 合約（`01-architecture.md` 的簽章）需要改時，先在群組提，再由提出者開 `contract/` PR。
