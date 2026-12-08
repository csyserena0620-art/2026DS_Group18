/**
 * UI 元件：每個元件只操作自己的 DOM，需要別人配合時一律呼叫 mediator.notify。
 * 安全規則：後端字串只用 textContent 放進 DOM，絕不使用 innerHTML。
 * 負責人：E
 */
import { mediator, Events } from './mediator.js';
import { viewControl } from './viewControl.js';

// ---------- 共用工具 ----------

/**
 * 建立元素。text 一律走 textContent；attrs 直接設為屬性。
 * @param {string} tag
 * @param {{className?: string, text?: string, attrs?: Record<string,string>}} [opts]
 * @param {Node[]} [children]
 */
function el(tag, { className, text, attrs } = {}, children = []) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  if (attrs) for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, v);
  for (const child of children) if (child) node.append(child);
  return node;
}

/** 只接受 http/https 網址，避免 javascript: 之類的連結；不合格回傳 null。 */
function safeHttpUrl(url) {
  try {
    const parsed = new URL(String(url));
    return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.href : null;
  } catch {
    return null;
  }
}

/** 顯示用網址：把 %E8%90%BD 之類的編碼還原成中文，失敗就原樣顯示。 */
function displayUrl(url) {
  try {
    return decodeURI(String(url));
  } catch {
    return String(url);
  }
}

/** 外部連結：新分頁開啟、rel="noopener"；網址不安全時改成純文字。 */
function externalLink(url, text, className) {
  const href = safeHttpUrl(url);
  if (!href) return el('span', { className, text });
  return el('a', { className, text, attrs: { href, target: '_blank', rel: 'noopener' } });
}

const formatScore = (n) => (Number.isFinite(Number(n)) ? Number(n).toFixed(1) : '—');

// ---------- 搜尋表單 ----------

class SearchForm {
  constructor(root) {
    this.form = root;
    this.input = root.querySelector('#q');
    this.kSelect = root.querySelector('#k');
    this.submitButton = root.querySelector('#search-button');

    this.input.addEventListener('input', () => this.input.setCustomValidity(''));
    this.form.addEventListener('submit', (e) => {
      e.preventDefault();
      this.submit();
    });
  }

  submit() {
    const q = this.input.value.trim();
    if (q === '') {
      this.input.setCustomValidity('請輸入至少一個關鍵字');
      this.input.reportValidity();
      return;
    }
    mediator.notify('searchForm', Events.SEARCH_SUBMIT, { q, k: Number(this.kSelect.value) });
  }

  /** 由 mediator 呼叫：搜尋進行中時停用按鈕。 */
  setBusy(busy) {
    this.submitButton.disabled = busy;
    this.form.setAttribute('aria-busy', String(busy));
  }
}

// ---------- 結果區 ----------

class ResultsView {
  constructor({ status, warnings, list }) {
    this.status = status;
    this.warnings = warnings;
    this.list = list;
  }

  #reset() {
    this.status.replaceChildren();
    this.status.className = 'status';
    this.status.removeAttribute('role');
    this.warnings.replaceChildren();
    this.list.replaceChildren();
  }

  showLoading(q) {
    this.#reset();
    this.status.classList.add('status--loading');
    this.status.append(el('span', { className: 'spinner', attrs: { 'aria-hidden': 'true' } }),
      el('span', { text: `正在搜尋「${q}」…` }));
  }

  /** @param {Error & {status?: number}} err */
  showError(err) {
    this.#reset();
    this.status.classList.add('status--error');
    this.status.setAttribute('role', 'alert');
    const title = err?.status === 400 ? '查詢格式有誤' : '搜尋失敗';
    this.status.append(el('strong', { text: `${title}：` }),
      el('span', { text: err?.message ?? '發生未知錯誤' }));
  }

  /** @param {{query:string, keywords:Array, results:Array, warnings:Array}} result */
  showResult(result) {
    this.#reset();

    for (const w of result?.warnings ?? []) {
      this.warnings.append(el('p', { className: 'warning', text: w, attrs: { role: 'note' } }));
    }

    const results = result?.results ?? [];
    if (results.length === 0) {
      this.status.classList.add('status--empty');
      this.status.append(el('strong', { text: '查無結果。' }),
        el('span', { text: '試試減少關鍵字，或改用其他說法。' }));
      return;
    }

    const keywords = (result.keywords ?? []).map((kw) => `${kw.text}（權重 ${kw.weight}）`).join('、');
    this.status.append(el('span', { text: `共 ${results.length} 筆結果` }),
      keywords ? el('span', { className: 'status__keywords', text: `｜關鍵字：${keywords}` }) : null);

    for (const page of results) this.list.append(this.#card(page, result.query));
  }

  #card(page, query) {
    const hits = Object.entries(page.hits ?? {}).sort((a, b) => b[1] - a[1]);
    const children = (page.topChildren ?? []).slice(0, 3);

    const header = el('header', { className: 'card__header' }, [
      el('span', { className: 'card__rank', text: `#${page.rank}`, attrs: { 'aria-label': `第 ${page.rank} 名` } }),
      el('h2', { className: 'card__title' }, [externalLink(page.url, page.title || displayUrl(page.url))]),
    ]);

    const hitList = hits.length === 0 ? null : el('ul', { className: 'tags', attrs: { 'aria-label': '命中詞' } },
      hits.map(([word, count]) => el('li', { className: 'tag', text: `${word} ×${count}` })));

    const childSection = children.length === 0 ? null : el('div', { className: 'card__children' }, [
      el('h3', { text: '相關子頁' }),
      el('ul', {}, children.map((c) => el('li', {}, [
        externalLink(c.url, c.title || displayUrl(c.url)),
        el('span', { className: 'muted', text: ` 總分 ${formatScore(c.totalScore)}` }),
      ]))),
    ]);

    const google = el('a', {
      className: 'card__google',
      text: 'Google 延伸搜尋',
      attrs: {
        href: `https://www.google.com/search?q=${encodeURIComponent(query ?? '')}`,
        target: '_blank',
        rel: 'noopener',
      },
    });

    return el('article', { className: 'card' }, [
      header,
      el('p', { className: 'card__url', text: displayUrl(page.url) }),
      el('p', { className: 'card__scores' }, [
        el('span', { text: `總分 ${formatScore(page.totalScore)}` }),
        el('span', { className: 'muted', text: `自身 ${formatScore(page.ownScore)}` }),
      ]),
      hitList,
      childSection,
      google,
    ]);
  }
}

// ---------- 組裝 ----------

function init() {
  mediator.register('viewControl', viewControl);
  mediator.register('searchForm', new SearchForm(document.getElementById('search-form')));
  mediator.register('results', new ResultsView({
    status: document.getElementById('status'),
    warnings: document.getElementById('warnings'),
    list: document.getElementById('results'),
  }));

  if (viewControl.isMock) document.getElementById('mock-badge').hidden = false;
}

init();
