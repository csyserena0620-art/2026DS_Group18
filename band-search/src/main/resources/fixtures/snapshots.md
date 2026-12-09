# 種子網址快照

2026-12-09 重新擷取 `application.properties` 原有的 20 個種子網址。可讀取的 15 頁取自實際網頁的 HTML，再依下列規則精簡後存檔。快照僅供課程離線展示與測試，內容以擷取當天為準，著作權屬原網站與作者。

## 精簡規則

1. 只保留正文區塊。維基百科取條目正文，不含頁尾導覽框、參考資料與外部連結；其他網站取 `<main>`、`<article>`，沒有就取 `<body>`。
2. 移除 `<script>`、`<style>`、圖片、表單、頁首、頁尾與導覽列，以及標籤上除了 `href` 以外的屬性。文字內容不改寫。
3. 連結只保留指向其他快照的網址，並改寫成 `index.json` 的索引鍵。維基百科的 `/wiki/條目` 連結統一改為 `/zh-tw/條目`。其餘連結移除 `<a>` 標籤但保留文字，避免快照模式出現大量「無法讀取」的子頁。
4. 每個檔案開頭以 HTML 註解標示來源網址與擷取日期。註解不會被計分。

維基百科內容依 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.zh-hant) 授權，原始作者與版本紀錄可由各條目的來源網址查閱。

## 已收錄（15 頁）

| 檔案 | 來源 |
|---|---|
| `blow-music.html` | <https://blow.streetvoice.com/> |
| `kktix-events.html` | <https://kktix.com/events?category_id=1> |
| `indievox-activities.html` | <https://www.indievox.com/activity/list> |
| `legacy.html` | <https://www.legacy.com.tw/>（實際導向 `/page/topic`，仍以種子網址為索引鍵） |
| `wiki-sunset-rollercoaster.html` | 維基百科〈落日飛車〉 |
| `wiki-no-party-for-cao-dong.html` | 維基百科〈草東沒有派對〉 |
| `wiki-taiwan-bands.html` | 維基百科〈臺灣樂團列表〉 |
| `tixcraft-activities.html` | <https://tixcraft.com/activity> |
| `wiki-fire-ex.html` | 維基百科〈滅火器樂團〉 |
| `wiki-accusefive.html` | 維基百科〈告五人〉 |
| `wiki-elephant-gym.html` | 維基百科〈大象體操〉 |
| `wiki-megaport-festival.html` | 維基百科〈大港開唱〉 |
| `zepp-new-taipei.html` | <https://www.zepp.co.jp/hall/newtaipei/> |
| `kktix-the-wall.html` | <https://thewalllivehouse.kktix.cc/> |
| `kktix-vagabond.html` | <https://vagabondfest.kktix.cc/> |

## 已從種子移除（5 頁，2026-12-09 以瀏覽器確認）

| 種子網址 | 查核結果 |
|---|---|
| `https://streetvoice.com/explore/` | HTTP 404，頁面顯示「很抱歉！這裡什麼都沒有...」。 |
| `https://streetvoice.com/sunsetrollercoaster/` | HTTP 404，頁面顯示「很抱歉！這裡什麼都沒有...」。 |
| `https://today.line.me/tw/v2/tab/music` | 音樂分頁已不存在，會導向 `/tw/v3/tab/music`，但內容是一般新聞的「推薦」頁，與音樂無關。 |
| `https://tw.news.yahoo.com/entertainment/music` | HTTP 404，導向 Yahoo 首頁的錯誤頁。 |
| `https://kma.kkbox.com/article/` | HTTP 404（nginx）。 |

這 5 個網址已從 `band.seeds` 移除，目前 15 個種子與上方 15 個快照一一對應。

可驗算的固定分數與完整三頁連結關係由測試用的 `src/test/resources/fixtures/golden/` 提供。
