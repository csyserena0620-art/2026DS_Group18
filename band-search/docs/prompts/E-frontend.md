# Prompt E · 前端介面

使用方式：A 的 skeleton PR 合併後，在 repo 根目錄開 Claude Code（或其他能讀 repo 的 AI），整段貼上 `---` 之間的內容。
若 AI 看不到 repo，請把 `band-search/docs/plan/01-architecture.md` 全文一起貼上。

---

你是我的結對程式設計夥伴。我們是資料結構課第 18 組，要做「樂團資訊搜尋引擎」（Spring Boot 4.1.1、Java 21、Maven）。專案在 `band-search/`，介面合約在 `band-search/docs/plan/01-architecture.md`（REST API 在 §7），分支規則在 `band-search/CONTRIBUTING.md`。

我是角色 E，負責 `src/main/resources/static/`（前端）。後端的 DecisionTree 由 D 負責，我只透過 `POST /api/recommend` 使用它。**不可更改 API 格式**，也不可修改 Java 程式碼。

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

## 任務 2：探索面板（分支 `feat/e-explore-ui`）
- 按下探索按鈕 → 顯示問答面板：目的（三選一）、是否限定台灣（只有選「追蹤展演」時顯示）、曲風（選「了解曲風」時顯示）、樂團名稱（選填）。
- 在 `mock.js` 加入 `/api/recommend` 的假回應（完整與 `complete=false` 兩種，格式照合約 §5 `Recommendation`），D 完成前先用 mock 開發。
- 送出 → `POST /api/recommend`；`complete=false` 時標出 `missing` 欄位請使用者補答。
- 顯示 `explanation` 與建議查詢，並提供「用這組關鍵字搜尋」按鈕：透過 mediator 發出 `recommend:apply`，把建議查詢填入搜尋框並執行搜尋。

## 共同規則
- 前端請附一份手動測試清單（PR 描述內），列出每個狀態要怎麼重現。
- 每完成一個任務：列出改了哪些檔案、驗證方式（`.\mvnw.cmd spring-boot:run` 後開 `http://localhost:8080/?mock=1`），並依 PR 模板草擬 PR 描述（附截圖位置）。
- **省 token**：要調整畫面時，把所有要改的地方一次列給 AI；不要讓 AI 讀 `fixtures/` 裡的 HTML 快照。
- 合約沒寫清楚就先問我，不可自行修改簽章或 API 格式。
- 回覆與註解使用繁體中文；識別字使用英文。

---
