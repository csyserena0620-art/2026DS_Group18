/**
 * 假後端（只在網址帶 ?mock=1 時由 viewControl 載入）。資料格式照 01-architecture.md §7；
 * 權重與分數照 golden-cases.md 的新規則：權重表以外的詞（樂團名）權重 3、標題含樂團名加 2 × 3、
 * 每個關鍵字最多算 5 次、總分 = 自身 + 0.5 × 子頁總分。
 * 用特定查詢重現各種畫面狀態：
 *   - 只有空白              → 400 INVALID_QUERY「請輸入關鍵字」（與 QueryParser 相同）
 *   - 查詢含「查無」        → 沒命中，改列相關的音樂推薦結果（不顯示查無提示）
 *   - 查詢含「離線」        → 所有來源都讀不到（空結果）
 *   - 查詢含「錯誤」        → 500 伺服器錯誤
 *   - 查詢含「落日非車」「茄子旦」「sunset rollercoster」 → §7 範例，另附 suggestedQuery（拼字提示）
 *   - 其他                  → §7 範例（含 warnings）
 * /api/recommend 依 §6.4 規則回應；沒選目的、或選追蹤展演卻沒答是否限定台灣 → complete=false。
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
    totalScore: 31.5,     // 21 × 1.5（標題就是這個樂團）
    baseScore: 21.0,      // 15 + 0.5 × 12
    ownScore: 15.0,       // 演唱會 1×3 + 落日飛車 2×3 + 標題含落日飛車 2×3
    hits: { '演唱會': 6, '落日飛車': 7 },
    topChildren: [{ url: 'https://zh.wikipedia.org/zh-tw/xxx', title: '某子頁', totalScore: 12.0 }],
  },
  {
    rank: 2,
    url: 'https://blow.streetvoice.com/',
    title: 'Blow 吹音樂 - 獨立音樂大小事',
    totalScore: 7.5,      // 3 + 0.5 × 9：子頁合計 21 超過自身 3 分，只算最高分的子頁
    ownScore: 3.0,
    hits: { '演唱會': 4, '落日飛車': 3 },
    topChildren: [
      { url: 'https://streetvoice.com/a/', title: '子頁 A', totalScore: 9.0 },
      { url: 'https://streetvoice.com/b/', title: '子頁 B', totalScore: 6.0 },
      { url: 'https://streetvoice.com/c/', title: '子頁 C', totalScore: 3.0 },
      { url: 'https://streetvoice.com/d/', title: '第 4 個子頁（前端應該不顯示）', totalScore: 3.0 },
    ],
  },
  {
    rank: 3,
    url: 'https://example.com/a-very-long-path/that-should-wrap-on-mobile-screens/without-breaking-layout?x=1',
    title: '<img src=x onerror=alert(1)> 標題含 HTML 也只會顯示成文字',
    totalScore: 2.25,     // 4.5 × 0.5（沒提到樂團名）
    baseScore: 4.5,       // 3 + 0.5 × 3
    ownScore: 3.0,
    hits: { '演唱會': 1 },
    topChildren: [{ url: 'javascript:alert(1)', title: '非 http 網址（不應變成連結）', totalScore: 3.0 }],
  },
];

const SAMPLE_KEYWORDS = [{ text: '演唱會', weight: 3 }, { text: '落日飛車', weight: 3 }];

/** 模擬 GET /api/search，回傳 { status, body }。 */
export async function search(q, k, extended = false) {
  await wait(DELAY_MS);
  const query = String(q ?? '');

  if (query.trim() === '') {
    return { status: 400, body: { error: 'INVALID_QUERY', message: '請輸入關鍵字' } };
  }
  if (query.includes('錯誤')) {
    return { status: 500, body: { error: 'INTERNAL', message: '模擬伺服器錯誤' } };
  }
  if (query.includes('離線')) {
    return { status: 200, body: { query, keywords: [], results: [], warnings: ['有 6 個網頁無法讀取，結果可能不完整'] } };
  }
  if (query.includes('查無')) {
    return {
      status: 200,
      body: {
        query,
        keywords: [{ text: query.trim(), weight: 3 }],
        results: SAMPLE_RESULTS.slice(0, Math.max(0, Number(k) || 10)),
        warnings: [],
      },
    };
  }

  // 延伸搜尋：多一筆外部搜尋找到的頁面，並列在 extraSources
  const results = extended ? [EXTENDED_RESULT, ...SAMPLE_RESULTS.map((r) => ({ ...r, rank: r.rank + 1 }))]
    : SAMPLE_RESULTS;
  return {
    status: 200,
    body: {
      query,
      keywords: SAMPLE_KEYWORDS,
      results: results.slice(0, Math.max(0, Number(k) || 10)),
      warnings: ['有 2 個網頁無法讀取，結果可能不完整'],
      extraSources: extended ? [EXTENDED_RESULT.url] : [],
      suggestedQuery: suggestedQueryFor(query),
    },
  };
}

/** 模擬拼字提示：查詢含拼錯的團名時回傳建議的查詢（只提示，結果照原查詢），否則為 null。 */
const MOCK_MISSPELLINGS = { '落日非車': '落日飛車', '茄子旦': '茄子蛋', 'sunset rollercoster': '落日飛車' };

function suggestedQueryFor(query) {
  let suggested = query.trim().replace(/\s+/g, ' ');
  for (const [wrong, right] of Object.entries(MOCK_MISSPELLINGS)) {
    suggested = suggested.replace(new RegExp(wrong, 'gi'), right);
  }
  return suggested === query.trim().replace(/\s+/g, ' ') ? null : suggested;
}

const EXTENDED_RESULT = {
  rank: 1,
  url: 'https://zh.wikipedia.org/wiki/示範：網路搜尋找到的頁面',
  title: '示範：延伸搜尋找到的頁面',
  totalScore: 27.0,     // 落日飛車 min(6, 5)×3 + 演唱會 4×3，沒有子頁
  ownScore: 27.0,
  hits: { '落日飛車': 6, '演唱會': 4 },
  topChildren: [],
};

// ---------- /api/recommend ----------

/** 完整建議的範例（goal=live、taiwanOnly=true、band=落日飛車），格式照 §5 Recommendation。 */
export const SAMPLE_RECOMMENDATION = {
  complete: true,
  missing: [],
  suggestedKeywords: ['演唱會', '台灣'],
  suggestedQuery: '落日飛車 演唱會 台灣',
  explanation: '你想追蹤展演，且只看台灣：建議搜尋「演唱會」並加上「台灣」。',
};

/** 答案不足的範例：缺少 taiwanOnly，其餘欄位為空。 */
export const SAMPLE_INCOMPLETE = {
  complete: false,
  missing: ['taiwanOnly'],
  suggestedKeywords: [],
  suggestedQuery: null,
  explanation: null,
};

const GOALS = ['live', 'works', 'style'];

/**
 * 模擬 POST /api/recommend，依合約 §6.4 的決策規則產生回應，回傳 { status, body }。
 * 只是讓前端能在 D 完成前開發；正式規則以 D 的 DecisionTree 為準。
 */
export async function recommend(req) {
  await wait(DELAY_MS);
  const goal = GOALS.includes(req?.goal) ? req.goal : null;
  const missing = [];
  if (!goal) missing.push('goal');
  else if (goal === 'live' && typeof req.taiwanOnly !== 'boolean') missing.push('taiwanOnly');
  if (missing.length > 0) {
    return { status: 200, body: { ...SAMPLE_INCOMPLETE, missing } };
  }

  let keywords;
  let explanation;
  if (goal === 'live') {
    keywords = req.taiwanOnly ? ['演唱會', '台灣'] : ['演唱會'];
    explanation = req.taiwanOnly
      ? '你想追蹤展演，且只看台灣：建議搜尋「演唱會」並加上「台灣」。'
      : '你想追蹤展演：建議搜尋「演唱會」。';
  } else if (goal === 'works') {
    keywords = ['成名曲'];
    explanation = '你想認識代表作：建議搜尋「成名曲」。';
  } else {
    const genre = (req.genre ?? '').trim();
    keywords = genre ? ['曲風', genre] : ['曲風'];
    explanation = genre ? `你想了解曲風：建議搜尋「曲風」並加上「${genre}」。` : '你想了解曲風：建議搜尋「曲風」。';
  }

  const band = (req.band ?? '').trim();
  const quoteIfNeeded = (term) => (/\s/.test(term) && !/["“”＂]/.test(term) ? `"${term}"` : term);
  return {
    status: 200,
    body: {
      complete: true,
      missing: [],
      suggestedKeywords: keywords,
      suggestedQuery: [band, ...keywords].filter(Boolean).map(quoteIfNeeded).join(' '),
      explanation,
    },
  };
}
