# 協作規則（GitHub 分支與 Pull Request）

## 1. 一次性設定（A 負責，在 GitHub 網頁操作）

Settings → Branches → Add branch ruleset，目標 `main`：

- [x] Require a pull request before merging，Required approvals = **1**
- [x] Dismiss stale approvals when new commits are pushed
- [x] Require status checks to pass → 勾選 `build`（CI 第一次跑過後才會出現）
- [x] Require branches to be up to date before merging
- [x] Block force pushes、Restrict deletions
- Settings → General → Pull Requests：只開啟 **Allow squash merging**，勾選 **Automatically delete head branches**

每位成員第一次 clone 後執行：

```powershell
git config --global core.autocrlf true
git config --global pull.rebase true
```

## 2. 分支模型

只有一條長期分支 `main`：**永遠可編譯、測試全過、可以展示**。所有工作都從最新的 `main` 開短期分支，合併後刪除。

命名：`<類型>/<角色代號>-<簡述>`，全小寫、用連字號分隔。

| 類型 | 用途 | 範例 |
|---|---|---|
| `feat/` | 新功能 | `feat/b-crawl-queue` |
| `fix/` | 修 bug | `fix/d-heap-tie-order` |
| `test/` | 只加測試或 fixture | `test/c-golden-fixtures` |
| `docs/` | 文件、報告 | `docs/b-seed-survey` |
| `chore/` | 建置、CI、部署 | `chore/a-deploy` |
| `contract/` | 修改 `band-search/docs/plan/01-architecture.md` 的簽章或 `model/` | `contract/add-fetched-at` |

## 3. 日常流程

```powershell
git switch main
git pull
git switch -c feat/c-query-parser
# ……寫程式、寫測試……
cd band-search; .\mvnw.cmd verify; cd ..      # 本機必須全綠才推
git add -A
git commit -m "feat(query): 實作 QueryParser 引號詞組解析"
git push -u origin feat/c-query-parser
# 到 GitHub 開 PR，指定 reviewer
```

PR 開著期間 `main` 有更新時：

```powershell
git fetch origin
git rebase origin/main
git push --force-with-lease     # 只能對自己的分支這樣做
```

## 4. Commit 訊息

格式：`<類型>(<範圍>): <繁中簡述>`，範圍為套件名稱。例如：

- `feat(crawler): CrawlQueue 以鏈結串列實作`
- `test(rank): RankHeap 同分時依網址排序`
- `fix(static): 修正查無結果時仍顯示載入中`

## 5. Pull Request 規則

- **大小**：每個 PR 只做一件事，程式碼盡量不超過 400 行（fixture 檔不算）。prompt 裡的每個「任務」對應一個 PR。
- **範圍**：只能改自己負責的路徑（見 `band-search/docs/plan/02-team-roles.md`）。需要別人的模組配合時，開 issue 或在群組提出，不要直接改。
- **合約變更**：`contract/` PR 需要 A **和**所有受影響模組負責人核准，且必須單獨成一個 PR，不可夾在功能 PR 裡。
- **合併**：CI 全綠 + 1 個核准後，由 **PR 作者**按 Squash and merge。
- **Reviewer 配對**（每個 PR 至少指定一位）：

| 作者 | Reviewer |
|---|---|
| A | 輪流指定 B～E 中與改動最相關的人 |
| B | D |
| C | B（C 也會改到 `crawler/`） |
| D | E（E 的探索面板會用到 D 的 DecisionTree） |
| E | C |
| 任何改到 `logic/`、`model/`、`config/` 的 PR | 另外加 A |

- **Review 期限**：被指定後 24 小時內回應；看不懂就直接留言發問。
- **Reviewer 檢查清單**：在本機切到該分支跑過 `.\mvnw.cmd verify`；簽章與合約一致；新增功能都有測試；沒有連網的測試；沒有寫死的金鑰、絕對路徑或 `System.out.println` 除錯輸出。

PR 模板（`.github/pull_request_template.md`）：

```markdown
## 做了什麼
<!-- 一兩句話；對應 prompt 的哪個任務 -->

## 用到的資料結構與複雜度
<!-- 例：CrawlQueue 鏈結串列，enqueue/dequeue O(1) -->

## 如何驗證
<!-- 指令，例如 .\mvnw.cmd test -Dtest=QueryParserTest；前端請附截圖 -->

## 檢查
- [ ] 本機 `mvnw verify` 通過
- [ ] 只改了自己負責的路徑
- [ ] 沒有更改合約簽章（或這是 contract/ PR）
- [ ] AI 產生的程式碼我都讀過，並能解釋
```

## 6. 使用 AI 的規則

- 用 `band-search/docs/prompts/` 內自己的 prompt，每次任務都從乾淨的分支開始。
- AI 產生的程式碼**由你負責**：合併前要讀懂，demo 與報告時要能解釋。
- 不要讓 AI 修改其他人的套件或合約；若 AI 認為合約需要修改，先在群組提出。
- 不要把 API 金鑰、密碼、個人資料貼給 AI 或寫進 repo。

**省 token 的做法**

- **每個任務開一個新對話**：對話越長，每一輪越貴。
- **不要讓 AI 打開整份網頁快照**：`fixtures/` 內的 `.html` 很大，請 AI 只看 `index.json` 或只讀前幾十行。
- **指定 AI 只看某些檔案**：例如「只看 `query/QueryParser.java` 和它的測試」，不要說「讀整個專案」。
- **前端修改一次講完**：把要改的地方一次列出來，不要一次只改一點。

## 7. 版本標記

每個里程碑合併後由 A 在 `main` 上打 tag 並建立 GitHub Release：`v0.1.0`（Stage 1）、`v0.2.0`（Stage 2）、`v0.3.0`（Stage 3）、`v1.0.0`（期末）。

```powershell
git switch main; git pull
git tag -a v0.1.0 -m "Stage 1：基本搜尋與加權計分"
git push origin v0.1.0
```
