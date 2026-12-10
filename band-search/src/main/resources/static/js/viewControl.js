/**
 * ViewControl（Singleton）：前端唯一負責呼叫後端 API 的物件。
 * 網址帶 ?mock=1 時改用 mock.js 的假資料，不需要後端。
 * 負責人：E
 */

/** 後端回傳非 2xx 時拋出的錯誤；message 優先使用後端的 message 欄位。 */
export class ApiError extends Error {
  constructor(status, code, message) {
    super(message);
    this.name = 'ApiError';
    this.status = status;   // HTTP 狀態碼；0 表示連線失敗
    this.code = code;       // 後端的 error 欄位，例如 INVALID_QUERY
  }
}

class ViewControl {
  static #instance = null;
  #mockPromise = null;

  constructor() {
    if (ViewControl.#instance) {
      throw new Error('ViewControl 是 Singleton，請使用 export 的 viewControl');
    }
    ViewControl.#instance = this;
  }

  static getInstance() {
    return ViewControl.#instance ?? new ViewControl();
  }

  get isMock() {
    return new URLSearchParams(window.location.search).get('mock') === '1';
  }

  /** GET /api/search?q=&k=[&mode=extended] → SearchResult */
  search(q, k, extended = false) {
    const params = new URLSearchParams({ q, k: String(k) });
    if (extended) params.set('mode', 'extended');
    return this.#request(`/api/search?${params}`, { method: 'GET' }, (mock) => mock.search(q, k, extended));
  }

  /** POST /api/recommend（body 為 RecommendRequest）→ Recommendation */
  recommend(request) {
    const init = {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(request),
    };
    return this.#request('/api/recommend', init, (mock) => mock.recommend(request));
  }

  /** 只在 mock 模式才載入 mock.js，正式環境不會下載它。 */
  #mock() {
    this.#mockPromise ??= import('./mock.js');
    return this.#mockPromise;
  }

  /**
   * 統一處理真實 API 與 mock：兩者都回傳 { status, body }。
   * @param {string} url
   * @param {RequestInit} init
   * @param {(mock: object) => Promise<{status:number, body:any}>} mockCall
   */
  async #request(url, init, mockCall) {
    let status;
    let body;
    if (this.isMock) {
      ({ status, body } = await mockCall(await this.#mock()));
    } else {
      let res;
      try {
        res = await fetch(url, { ...init, headers: { Accept: 'application/json', ...init.headers } });
      } catch {
        throw new ApiError(0, 'NETWORK', '無法連線到伺服器，請確認後端是否已啟動');
      }
      status = res.status;
      body = await res.json().catch(() => null);
    }

    if (status >= 200 && status < 300) return body;

    const code = body?.error ?? 'HTTP_ERROR';
    const message = typeof body?.message === 'string' && body.message
      ? body.message
      : `伺服器回應錯誤（HTTP ${status}）`;
    throw new ApiError(status, code, message);
  }
}

/** 全站唯一的 ViewControl 實例。 */
export const viewControl = ViewControl.getInstance();
