# Prompt E · 前端與推薦

使用方式：A 的 skeleton PR 合併後，在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），整段貼上 `---` 之間的內容。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做「樂團資訊搜尋引擎」（Spring Boot 4.1.1、Java 21、Maven）。專案在 `band-search/`，介面合約在 `band-search/docs/plan/01-architecture.md`（REST API 在 §7，決策規則在 §6.4），分支規則在 `band-search/CONTRIBUTING.md`。

我是角色 E，負責 `src/main/resources/static/`（前端）與 `com.group18.band.recommend` 套件（純 Java，不可使用 Spring 註解）。**不可更改公開簽章**，也不可修改其他套件。

## 任務 1：前端搜尋頁（分支 `feat/e-search-ui`）
用 HTML + CSS + 原生 JavaScript（ES modules，不用任何建置工具或框架）實作：
- `index.html`、`css/style.css`、`js/mediator.js`、`js/viewControl.js`、`js/ui.js`、`js/mock.js`。
- **Mediator 模式**：`mediator.js` 提供 `register(name, component)` 與 `notify(sender, event, payload)`；UI 元件之間不可直接互相呼叫，一律透過 mediator。事件名稱：`search:submit`、`search:result`、`search:error`、`explore:submit`、`recommend:result`、`recommend:apply`。
- **ViewControl**：`viewControl.js` 匯出單一實例（singleton），唯一負責呼叫後端：`GET /api/search?q=&k=`、`POST /api/recommend`。網址帶 `?mock=1` 時改讀 `mock.js`（照合約 §7 的 JSON 範例），讓我不用等後端。
- 畫面：搜尋框（placeholder 提示「以空白分隔，"..." 視為同一詞組」）、K 值選單（5／10／20）、搜尋按鈕、探索按鈕。
- 結果卡片：名次、標題（連到原網址，新分頁開啟、加上 `rel="noopener"`）、網址、總分與自身分數、命中詞標籤（例如「演唱會 ×6」）、最多 3 個子頁連結、一個「Google 延伸搜尋」連結（`https://www.google.com/search?q=` + `encodeURIComponent(查詢)`）。
- 狀態：載入中、查無結果、400 錯誤訊息（顯示後端 `message`）、`warnings` 黃色提示列、提示「演出資訊以主辦單位公告為準」。
- 所有後端字串用 `textContent` 放入 DOM，**不可用 innerHTML 插入資料**（避免 XSS）。
- 手機寬度（375px）版面不能破版；色彩對比符合 WCAG AA。

## 任務 2：DecisionTree（分支 `feat/e-decision-tree`）
1. `DecisionNode`：內部節點保存 `key` 與 `Map<String, DecisionNode> branches`；葉節點保存建議關鍵字與說明。
2. `DecisionTree.defaultTree()`：根節點問 `goal`（`live`／`works`／`style`）；`live` 再問 `taiwanOnly`（`true`／`false`）。規則照合約 §6.4。
3. `evaluate(ans)`：從根往下走，答案為 null／空白 → 回傳 `complete=false`，`missing` 列出該欄位；答案不在分支中也視為缺少。到達葉節點後組出 `suggestedKeywords`；`style` 且有 `genre` 時加入 genre（trim 後）；`suggestedQuery` = band（含空白時加上雙引號）＋ 關鍵字，以空白連接；band 為空時不加。時間複雜度 O(h)。
4. 測試：三種 goal 的各個分支、缺少 goal、`live` 缺少 taiwanOnly、不合法的 goal、band 含空白、genre 為空白字串。

## 任務 3：探索面板（分支 `feat/e-explore-ui`）
- 按下探索按鈕 → 顯示問答面板：目的（三選一）、是否限定台灣（只有選「追蹤展演」時顯示）、曲風（選「了解曲風」時顯示）、樂團名稱（選填）。
- 送出 → `POST /api/recommend`；`complete=false` 時標出 `missing` 欄位請使用者補答。
- 顯示 `explanation` 與建議查詢，並提供「用這組關鍵字搜尋」按鈕：透過 mediator 發出 `recommend:apply`，把建議查詢填入搜尋框並執行搜尋。

## 共同規則
- Java 測試不可連網；前端請附一份手動測試清單（PR 描述內），列出每個狀態要怎麼重現。
- 每完成一個任務：列出改了哪些檔案、驗證方式（`.\mvnw.cmd spring-boot:run` 後開 `http://localhost:8080/?mock=1`），並依 PR 模板草擬 PR 描述（附截圖位置）。
- 合約沒寫清楚就先問我，不可自行修改簽章或 API 格式。
- 回覆與註解使用繁體中文；識別字使用英文。

---
