/**
 * Mediator 模式：所有 UI 元件與 ViewControl 只認識 mediator，彼此不直接呼叫。
 * 元件透過 notify(sender, event, payload) 回報事件，由 mediator 決定要通知誰、做什麼。
 * 負責人：E
 */

/** 事件名稱集中定義，避免拼錯字。 */
export const Events = Object.freeze({
  SEARCH_SUBMIT: 'search:submit',
  SEARCH_RESULT: 'search:result',
  SEARCH_ERROR: 'search:error',
  EXPLORE_SUBMIT: 'explore:submit',
  RECOMMEND_RESULT: 'recommend:result',
  RECOMMEND_APPLY: 'recommend:apply',
});

class Mediator {
  /** 元件名稱 → 元件物件 */
  #components = new Map();
  /** 每次送出搜尋就 +1，用來丟掉較慢回來的舊回應 */
  #searchToken = 0;

  register(name, component) {
    this.#components.set(name, component);
  }

  /** 取得已註冊的元件；沒註冊（例如還沒實作的面板）時回傳 null，讓流程不中斷。 */
  #get(name) {
    return this.#components.get(name) ?? null;
  }

  notify(sender, event, payload) {
    switch (event) {
      case Events.SEARCH_SUBMIT:
        this.#onSearchSubmit(payload);
        break;
      case Events.SEARCH_RESULT:
        this.#get('results')?.showResult(payload);
        this.#get('searchForm')?.setBusy(false);
        break;
      case Events.SEARCH_ERROR:
        this.#get('results')?.showError(payload);
        this.#get('searchForm')?.setBusy(false);
        break;
      default:
        console.warn(`[mediator] 未處理的事件 ${event}（來自 ${sender}）`);
    }
  }

  /** payload：{ q, k } */
  async #onSearchSubmit({ q, k }) {
    const token = ++this.#searchToken;
    this.#get('searchForm')?.setBusy(true);
    this.#get('results')?.showLoading(q);
    try {
      const result = await this.#get('viewControl').search(q, k);
      if (token === this.#searchToken) this.notify('viewControl', Events.SEARCH_RESULT, result);
    } catch (err) {
      if (token === this.#searchToken) this.notify('viewControl', Events.SEARCH_ERROR, err);
    }
  }
}

/** 全頁共用一個 mediator。 */
export const mediator = new Mediator();
