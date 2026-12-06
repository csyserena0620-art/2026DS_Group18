/**
 * 假後端（只在網址帶 ?mock=1 時由 viewControl 載入）。資料格式照 01-architecture.md §7。
 * 用特定查詢重現各種畫面狀態：
 *   - 查詢含奇數個 "        → 400 INVALID_QUERY「引號未成對」
 *   - 查詢含「查無」        → 查無結果
 *   - 查詢含「錯誤」        → 500 伺服器錯誤
 *   - 其他                  → §7 範例（含 warnings）
 * 負責人：E
 */

const DELAY_MS = 600;   // 模擬網路延遲，才看得到「載入中」

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** §7 的範例結果，再加兩筆以便檢查多張卡片、子頁上限與 XSS 防護。 */
const SAMPLE_RESULTS = [
  {
    rank: 1,
    url: 'https://zh.wikipedia.org/zh-tw/落日飛車',
    title: '落日飛車 - 維基百科',
    totalScore: 25.0,
    ownScore: 5.0,
    hits: { '演唱會': 6, '落日飛車': 7 },
    topChildren: [{ url: 'https://zh.wikipedia.org/zh-tw/xxx', title: '某子頁', totalScore: 11.0 }],
  },
  {
    rank: 2,
    url: 'https://streetvoice.com/explore/',
    title: 'StreetVoice 街聲 - 探索獨立音樂',
    totalScore: 18.0,
    ownScore: 3.0,
    hits: { '演唱會': 4, '落日飛車': 3 },
    topChildren: [
      { url: 'https://streetvoice.com/a/', title: '子頁 A', totalScore: 7.0 },
      { url: 'https://streetvoice.com/b/', title: '子頁 B', totalScore: 5.0 },
      { url: 'https://streetvoice.com/c/', title: '子頁 C', totalScore: 2.0 },
      { url: 'https://streetvoice.com/d/', title: '第 4 個子頁（前端應該不顯示）', totalScore: 1.0 },
    ],
  },
  {
    rank: 3,
    url: 'https://example.com/a-very-long-path/that-should-wrap-on-mobile-screens/without-breaking-layout?x=1',
    title: '<img src=x onerror=alert(1)> 標題含 HTML 也只會顯示成文字',
    totalScore: 3.0,
    ownScore: 3.0,
    hits: { '演唱會': 1 },
    topChildren: [{ url: 'javascript:alert(1)', title: '非 http 網址（不應變成連結）', totalScore: 1.0 }],
  },
];

const SAMPLE_KEYWORDS = [{ text: '演唱會', weight: 3 }, { text: '落日飛車', weight: 1 }];

/** 模擬 GET /api/search，回傳 { status, body }。 */
export async function search(q, k) {
  await wait(DELAY_MS);
  const query = String(q ?? '');

  if (query.trim() === '') {
    return { status: 400, body: { error: 'INVALID_QUERY', message: '查詢不可為空白' } };
  }
  if ((query.match(/"/g) ?? []).length % 2 === 1) {
    return { status: 400, body: { error: 'INVALID_QUERY', message: '引號未成對' } };
  }
  if (query.includes('錯誤')) {
    return { status: 500, body: { error: 'INTERNAL', message: '模擬伺服器錯誤' } };
  }
  if (query.includes('查無')) {
    return { status: 200, body: { query, keywords: [], results: [], warnings: [] } };
  }

  return {
    status: 200,
    body: {
      query,
      keywords: SAMPLE_KEYWORDS,
      results: SAMPLE_RESULTS.slice(0, Math.max(0, Number(k) || 10)),
      warnings: ['有 2 個網頁無法讀取，結果可能不完整'],
    },
  };
}
