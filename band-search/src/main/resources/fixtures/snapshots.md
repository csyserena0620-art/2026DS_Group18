# 種子網址快照

2026-12-06 以瀏覽器檢查 `application.properties` 的 20 個種子網址。對有可用內容的 15 頁整理精簡 HTML，保留來源標題、可見內容摘要，以及部分同樣有快照的相關連結。快照供離線展示與測試，頁面內容以擷取當天為準。直接可讀的原始網址標在各頁的 canonical 屬性。維基百科頁面的摘要與連結依各條目內容整理，原始條目作者與授權可由來源頁查閱。

`index.json` 使用爬蟲正規化後的網址，例如非根路徑省略結尾斜線，保留查詢參數和百分比編碼。有可用內容的重新導向仍以原始種子網址做索引，例如 Legacy 首頁。

| 未收錄的種子 | 查核結果 |
|---|---|
| `https://streetvoice.com/explore/` | 只顯示「這裡什麼都沒有」的錯誤頁。 |
| `https://streetvoice.com/sunsetrollercoaster/` | 只顯示「這裡什麼都沒有」的錯誤頁。 |
| `https://today.line.me/tw/v2/tab/music` | 瀏覽器安全性限制，無法確認內容。 |
| `https://tw.news.yahoo.com/entertainment/music` | 重新導向至帶有 404 參數的 Yahoo 首頁。 |
| `https://kma.kkbox.com/article/` | 回傳 404。 |

可驗算的固定分數與完整三頁連結關係由測試用的 `src/test/resources/fixtures/golden/` 提供。
