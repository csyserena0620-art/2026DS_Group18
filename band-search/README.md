# 樂團資訊搜尋引擎（Smart Ranking "BAND"）

資料結構課第 18 組期末專案。使用者輸入樂團名稱與關鍵字，系統爬取指定音樂平台與售票網站，依「關鍵字出現次數 × 權重」計分，把子頁分數彙整回母頁，再用 Min-Heap 取前 K 名；另提供決策樹式的探索推薦。

## 文件

| 文件 | 內容 |
|---|---|
| [docs/plan/01-architecture.md](docs/plan/01-architecture.md) | 可執行系統架構：套件結構、介面合約、REST API、設定 |
| [docs/plan/02-team-roles.md](docs/plan/02-team-roles.md) | 五人分工、依賴關係、每週時程 |
| [docs/prompts/](docs/prompts/) | 每個人直接貼給 AI 的專屬 prompt（A～E） |
| [CONTRIBUTING.md](CONTRIBUTING.md) | GitHub 分支、Commit、Pull Request 規則 |
| [docs/plan/03-test-and-deploy.md](docs/plan/03-test-and-deploy.md) | 從單元測試到部署的六層流程與驗收表 |

## 快速開始

```powershell
cd band-search             # 從 repo 根目錄進入
.\mvnw.cmd verify          # 編譯 + 全部測試
.\mvnw.cmd spring-boot:run # 開 http://localhost:8080
```

目前是骨架：所有類別已建立，方法內容為 `TODO(負責人代號)`，尚未實作的 API 會回傳 HTTP 501。各自的工作從 `docs/prompts/` 開始。

若出現 `JAVA_HOME environment variable is not defined correctly`，代表 JAVA_HOME 指向不存在的 JDK 資料夾，請到「系統環境變數」改成實際的 JDK 21 安裝路徑。

本資料夾是期末專案；`../HW8_group18/` 是 HW8 作業，兩者分開，互不影響。
