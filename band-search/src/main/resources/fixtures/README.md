# 種子網址可行性調查

2026-12-08（台北時間）以 `application.properties` 的 20 筆原始網址、使用者代理、5000 ms 逾時和 300 ms 間隔逐一調查。先檢查 robots.txt，再讀取允許的頁面。表內 HTTP 狀態為重新導向後的最終回應，正文字數只統計成功取得的 HTML，移除 `script`、`style`、`noscript`、`template` 後以 Unicode 字元計數。

JavaScript 欄描述 jsoup 收到的靜態頁面。「已有正文」表示無須執行 JavaScript 就讀到至少 100 字。「疑似需要」表示靜態正文少於 100 字且頁面含腳本，需瀏覽器才能確認。「未判定」表示沒有成功取得 HTML。現況可能隨網站更新而改變。

| # | 種子網址 | HTTP | 正文字數 | JavaScript | robots.txt | 展示建議 |
|---|---|---|---:|---|---|---|
| 01 | <https://streetvoice.com/explore/> | 404 | — | 未判定 | 允許 | 排除 |
| 02 | <https://streetvoice.com/sunsetrollercoaster/> | 404 | — | 未判定 | 允許 | 排除 |
| 03 | <https://blow.streetvoice.com/> | 200 | 1338 | 已有正文 | 允許 | live |
| 04 | <https://kktix.com/events?category_id=1> | 403 | — | 未判定 | 允許 | 只用快照 |
| 05 | <https://www.indievox.com/activity/list> | 200 | 1772 | 已有正文 | 允許 | live |
| 06 | <https://www.legacy.com.tw/> | 200 | 1476 | 已有正文 | 允許 | live |
| 07 | <https://zh.wikipedia.org/zh-tw/%E8%90%BD%E6%97%A5%E9%A3%9B%E8%BB%8A> | 200 | 7508 | 已有正文 | 允許 | live |
| 08 | <https://zh.wikipedia.org/zh-tw/%E8%8D%89%E6%9D%B1%E6%B2%92%E6%9C%89%E6%B4%BE%E5%B0%8D> | 200 | 12782 | 已有正文 | 允許 | live |
| 09 | <https://zh.wikipedia.org/zh-tw/%E5%8F%B0%E7%81%A3%E6%A8%82%E5%9C%98%E5%88%97%E8%A1%A8> | 200 | 12254 | 已有正文 | 允許 | live |
| 10 | <https://tixcraft.com/activity> | 200 | 17364 | 已有正文 | 允許 | live |
| 11 | <https://zh.wikipedia.org/zh-tw/%E6%BB%85%E7%81%AB%E5%99%A8%E6%A8%82%E5%9C%98> | 200 | 23616 | 已有正文 | 允許 | live |
| 12 | <https://zh.wikipedia.org/zh-tw/%E5%91%8A%E4%BA%94%E4%BA%BA> | 200 | 16028 | 已有正文 | 允許 | live |
| 13 | <https://zh.wikipedia.org/zh-tw/%E5%A4%A7%E8%B1%A1%E9%AB%94%E6%93%8D> | 200 | 8810 | 已有正文 | 允許 | live |
| 14 | <https://zh.wikipedia.org/zh-tw/%E5%A4%A7%E6%B8%AF%E9%96%8B%E5%94%B1> | 200 | 21921 | 已有正文 | 允許 | live |
| 15 | <https://www.zepp.co.jp/hall/newtaipei/> | 200 | 3960 | 已有正文 | 允許 | live |
| 16 | <https://thewalllivehouse.kktix.cc/> | 200 | 10019 | 已有正文 | 允許 | live |
| 17 | <https://vagabondfest.kktix.cc/> | 200 | 1963 | 已有正文 | 允許 | live |
| 18 | <https://today.line.me/tw/v2/tab/music> | 200 | 4500 | 已有正文 | 允許 | live |
| 19 | <https://tw.news.yahoo.com/entertainment/music> | 404 | — | 未判定 | 允許 | 排除 |
| 20 | <https://kma.kkbox.com/article/> | 404 | — | 未判定 | 允許 | 排除 |

共 15 筆適合 live。第 4 筆回傳 403，展示時只使用已取得且可用的快照。第 1、2、19、20 筆回傳 404，建議從展示種子排除。

**後續處理（2026-12-09）**：第 1、2、19、20 筆，以及第 18 筆 LINE TODAY，已從 `band.seeds` 移除，目前種子為 15 個。第 18 筆雖然回傳 200，但音樂分頁已取消，網址會導向 `/tw/v3/tab/music`，內容是一般新聞的「推薦」頁，與音樂無關。詳見 `snapshots.md`。

### 本機重跑（Windows PowerShell）

在 `band-search/` 執行。Maven 測試維持 `@Disabled`，以下指令手動呼叫調查程式。

```powershell
.\mvnw.cmd test-compile
$jsoup = Join-Path $HOME '.m2\repository\org\jsoup\jsoup\1.21.1\jsoup-1.21.1.jar'
java -cp "target/classes;target/test-classes;$jsoup" com.group18.band.crawler.SeedProbe
```
