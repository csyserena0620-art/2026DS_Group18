# Prompt D · 樹狀結構與排名

使用方式：A 的 skeleton PR 合併後，在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），整段貼上 `---` 之間的內容。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做「樂團資訊搜尋引擎」（Spring Boot 4.1.1、Java 21、Maven）。專案在 `band-search/`，介面合約在 `band-search/docs/plan/01-architecture.md`，分支規則在 `band-search/CONTRIBUTING.md`。

我是角色 D，負責 `com.group18.band.rank` 與 `com.group18.band.recommend` 兩個套件（系統中所有的樹）。它們都是**純 Java**，不可使用 Spring 註解。類別空殼已存在，請依 §6.3、§6.4 的簽章實作，**不可更改公開簽章**，也不可修改其他套件。計分器由 C 負責，我這邊一律透過 `Function<String, ScoreDetail>` 取得分數，測試時用 lambda 假造，不需要等 C 完成。

## 任務 1：WebNode 與 WebTree（分支 `feat/d-web-tree`）
1. `WebNode`：`children` 用 `ArrayList`；`setOwnScore` 寫入 ownScore 與 ownHits；`calculateSum()` 假設子節點已經算好：`sum = ownScore + Σ child.sum`，`totalHits` = ownHits 與每個子節點 totalHits 逐鍵相加。每次呼叫都**覆寫**舊值（同一棵樹可能被重複計分）。
2. `WebTree.postOrderTraverse(visit)`：**後序**走訪（先所有子節點，再自己）。可以寫遞迴版本，再另寫一個用顯式堆疊的迭代版本當作私有方法，並用測試確認兩者順序一致（報告會用到）。
3. `WebTree.applyScores(scorer)`：在後序走訪中，對每個節點先 `setOwnScore(scorer.apply(bodyText))` 再 `calculateSum()`。
4. 測試：計畫書範例：母頁 5、葉子 11 與 9 → 母頁 sum = 25；三層樹；只有根節點；重複呼叫 `applyScores` 結果不會累加；走訪順序斷言。

## 任務 2：RankHeap（分支 `feat/d-rank-heap`）
1. 內部使用 `java.util.PriorityQueue<WebNode>`，比較器讓**堆頂是目前保留項目中最差的一筆**：分數較低者較差；同分時 url 字典序**較大**者較差。
2. `insert`：k ≤ 0 時不做事；未滿 k 直接 `offer`；已滿時只有新節點「優於」堆頂才 `poll` 再 `offer`。
3. `getTopK()`：反覆 `poll` 到空，再反轉清單 → 總分遞減，同分時 url 遞增。**不可**直接走訪 PriorityQueue 並假設已排序。呼叫後 heap 清空即可（在 Javadoc 註明）。
4. 測試：k = 0、k < 0、候選少於 k、候選多於 k、全部同分（應依 url 排序）、隨機 1,000 筆資料與「全部排序後取前 k」的結果比對。

## 任務 3：WebTreeBuilder 與 RankingService（分支 `feat/d-ranking-service`）
1. `WebTreeBuilder.build(result)`：`pages` 為空回傳 null；第一筆（parentUrl == null）是根；用 `HashMap<String, WebNode>` 依 BFS 順序掛到父節點，找不到父節點時掛在根節點下。
2. `RankingService.rank(trees, scorer, k)`：略過 null 樹；每棵樹 `applyScores`；根節點 sum ≤ 0 的排除；其餘根節點放入 `RankHeap`；把 `getTopK()` 轉成 `RankedPage`（rank 從 1 開始；`hits` 用根節點 totalHits；`topChildren` 取根的直接子節點中 sum > 0 的前 3 名，依 sum 遞減、同分依 url 遞增）。**只有根頁參與排名**，子頁不與母頁同時列入。
3. 測試：兩棵樹排名、零分根頁被排除、子頁分數高但不能單獨出現在結果中、topChildren 最多 3 筆。

## 任務 4：DecisionTree（分支 `feat/d-decision-tree`）
前端探索面板（E）會透過 `POST /api/recommend` 呼叫這裡，請照合約 §6.4 的規則實作，回傳格式不可更改。
1. `DecisionNode`：內部節點保存 `key` 與 `Map<String, DecisionNode> branches`；葉節點保存建議關鍵字與說明。加上需要的 getter（例如 `isLeaf()`）供 `DecisionTree` 使用。
2. `DecisionTree.defaultTree()`：根節點問 `goal`（`live`／`works`／`style`）；`live` 再問 `taiwanOnly`（`true`／`false`）。樹高 h = 2。
3. `evaluate(ans)`：從根往下走，答案為 null／空白 → 回傳 `complete=false`，`missing` 列出該欄位；答案不在分支中也視為缺少。到達葉節點後組出 `suggestedKeywords`；`style` 且有 `genre` 時加入 genre（trim 後）；`suggestedQuery` = band（含空白時加上雙引號）＋ 關鍵字，以空白連接；band 為空時不加。時間複雜度 O(h)。
4. 測試：三種 goal 的各個分支、缺少 goal、`live` 缺少 taiwanOnly、不合法的 goal、band 含空白、genre 為空白字串，以及 `告五人` + live + 台灣 → `告五人 演唱會 台灣`。

## 共同規則
- 測試不可連網。
- 每完成一個任務：列出改了哪些檔案、`.\mvnw.cmd test -Dtest=類別名` 驗證指令，並依 PR 模板草擬 PR 描述（附時間複雜度：後序走訪 O(N)、Top-K O(R log k)、決策樹 O(h)）。
- 合約沒寫清楚就先問我，不可自行修改簽章。
- 回覆與註解使用繁體中文；識別字使用英文。

---
