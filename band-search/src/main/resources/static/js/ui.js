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
  appendAll(node, ...children);
  return node;
}

/**
 * 依序加入子節點，略過 null／undefined／false。
 * 不可直接用 Element.append(條件 ? 元素 : null)：append 會把 null 轉成文字 "null" 顯示在畫面上。
 * @param {Element} parent
 * @param {...(Node|null|undefined|false)} nodes
 */
function appendAll(parent, ...nodes) {
  for (const node of nodes) {
    if (node !== null && node !== undefined && node !== false) parent.append(node);
  }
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

/** 分數明細用：整數不帶小數（20），其餘保留一位（12.5）。 */
const formatPoints = (n) => (Number.isInteger(n) ? String(n) : n.toFixed(1));

/** 四捨五入到小數一位，和畫面上顯示的精度一致。 */
const roundPoint = (n) => Math.round(n * 10) / 10;

/**
 * 總分拆成自身、子頁貢獻與倍率加成：
 * 子頁貢獻 = baseScore - ownScore；倍率加成 = totalScore - baseScore，倍率小於 1 時為負數。
 * 三項都用顯示的精度相減，加起來一定等於畫面上的總分。
 * 比例條以總分為 100%；被扣分時改以倍率前的總分為 100%，只畫自身與子頁。
 */
function scoreBreakdown(page) {
  const points = (n) => Math.max(0, roundPoint(Number(n) || 0));
  const total = points(page.totalScore);
  const base = page.baseScore == null ? total : points(page.baseScore);
  const own = Math.min(base, points(page.ownScore));
  const children = roundPoint(base - own);
  const bonus = roundPoint(total - base);
  const multiplier = base === 0 ? 1 : Number(page.totalScore) / Number(page.baseScore ?? page.totalScore);
  const whole = Math.max(total, base);
  if (whole === 0) return { total, own, children, bonus, multiplier, ownPercent: 0, childPercent: 0, bonusPercent: 0 };
  const ownPercent = Math.round((own / whole) * 100);
  const childPercent = bonus > 0 ? Math.round((children / whole) * 100) : 100 - ownPercent;
  return { total, own, children, bonus, multiplier, ownPercent, childPercent, bonusPercent: 100 - ownPercent - childPercent };
}

let detailsSerial = 0;

// ---------- 搜尋表單 ----------

class SearchForm {
  constructor(root) {
    this.form = root;
    this.input = root.querySelector('#q');
    this.kSelect = root.querySelector('#k');
    this.submitButton = root.querySelector('#search-button');
    this.extendedBox = root.querySelector('#extended');

    this.wordButtons = [...root.querySelectorAll('[data-word]')];

    this.input.addEventListener('input', () => {
      this.input.setCustomValidity('');
      this.#syncWords();
    });
    // 分類膠帶：把關鍵字加進搜尋框，再點一次拿掉；不會直接送出，方便再補樂團名
    this.wordButtons.forEach((button) => {
      button.addEventListener('click', () => this.#toggleWord(button.dataset.word));
    });
    // 範例查詢：屬於搜尋表單自己的按鈕，點了直接帶入並搜尋
    root.querySelectorAll('[data-example]').forEach((chip) => {
      chip.addEventListener('click', () => this.setQueryAndSubmit(chip.dataset.example));
    });
    this.form.addEventListener('submit', (e) => {
      e.preventDefault();
      this.submit();
    });
  }

  #words() {
    return this.input.value.split(/\s+/).filter(Boolean);
  }

  #toggleWord(word) {
    const words = this.#words();
    const next = words.includes(word) ? words.filter((w) => w !== word) : [...words, word];
    this.input.value = next.join(' ');
    this.input.setCustomValidity('');
    this.#syncWords();
    this.input.focus();
  }

  /** 膠帶的選取狀態永遠跟著搜尋框的內容走。 */
  #syncWords() {
    const words = this.#words();
    this.wordButtons.forEach((b) => b.setAttribute('aria-pressed', String(words.includes(b.dataset.word))));
  }

  submit() {
    const q = this.input.value.trim();
    if (q === '') {
      this.input.setCustomValidity('請輸入關鍵字');
      this.input.reportValidity();
      return;
    }
    mediator.notify('searchForm', Events.SEARCH_SUBMIT, {
      q,
      k: Number(this.kSelect.value),
      extended: Boolean(this.extendedBox?.checked),
    });
  }

  /** 由 mediator 呼叫（recommend:apply）：填入建議查詢並送出。 */
  setQueryAndSubmit(query) {
    this.input.value = String(query ?? '');
    this.input.setCustomValidity('');
    this.#syncWords();
    this.submit();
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

  /** 把結果區捲到畫面中（結果在音箱頭與探索面板下方）。 */
  reveal() {
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const target = this.warnings.childElementCount > 0 ? this.warnings : this.status;   // 拼字提示與警告也要看得到
    target.scrollIntoView({ behavior: reduced ? 'auto' : 'smooth', block: 'start' });
  }

  showLoading(q) {
    this.#reset();
    this.status.classList.add('status--loading');
    appendAll(this.status, el('span', { className: 'spinner', attrs: { 'aria-hidden': 'true' } }),
      el('span', { text: `正在搜尋「${q}」…` }));
  }

  /** @param {Error & {status?: number}} err */
  showError(err) {
    this.#reset();
    this.status.classList.add('status--error');
    this.status.setAttribute('role', 'alert');
    const title = err?.status === 400 ? '查詢格式有誤' : '搜尋失敗';
    appendAll(this.status, el('strong', { text: `${title}：` }),
      el('span', { text: err?.message ?? '發生未知錯誤' }));
  }

  /** @param {{query:string, keywords:Array, results:Array, warnings:Array, suggestedQuery?:string|null}} result */
  showResult(result) {
    this.#reset();

    const suggestion = this.#suggestion(result?.suggestedQuery);
    if (suggestion) this.warnings.append(suggestion);

    for (const w of result?.warnings ?? []) {
      this.warnings.append(el('p', { className: 'warning', text: w, attrs: { role: 'note' } }));
    }

    const results = result?.results ?? [];
    if (results.length === 0) {
      this.status.classList.add('status--empty');
      // 後端查無命中時會自動改列推薦結果；會走到這裡只剩「所有來源網站都讀不到」
      appendAll(this.status, el('strong', { text: '暫時無法取得資料。' }),
        el('span', { text: '來源網站目前連不上，請稍後再試。' }));
      return;
    }

    const keywords = (result.keywords ?? []).map((kw) => `${kw.text}（權重 ${kw.weight}）`).join('、');
    const extra = new Set(result.extraSources ?? []);
    appendAll(this.status, el('span', { text: `共 ${results.length} 筆結果` }),
      keywords ? el('span', { className: 'status__keywords', text: `｜關鍵字：${keywords}` }) : null,
      extra.size > 0
        ? el('span', { className: 'status__keywords', text: `｜延伸搜尋另外加入 ${extra.size} 個網頁` })
        : null);

    for (const page of results) this.list.append(this.#card(page, result.query, extra.has(page.url)));
  }

  /** 樂團名疑似拼錯時的「你是不是要找：…」；點了就用建議的查詢重新搜尋。沒有建議時回傳 null。 */
  #suggestion(suggestedQuery) {
    const query = typeof suggestedQuery === 'string' ? suggestedQuery.trim() : '';
    if (query === '') return null;
    const link = el('button', { className: 'suggestion__link', text: query, attrs: { type: 'button' } });
    link.addEventListener('click', () => {
      mediator.notify('results', Events.SUGGESTION_APPLY, { query });
    });
    return el('p', { className: 'suggestion', attrs: { role: 'note' } }, [
      el('span', { text: '你是不是要找：' }),
      link,
    ]);
  }

  #card(page, query, fromExtendedSearch) {
    const hits = Object.entries(page.hits ?? {}).sort((a, b) => b[1] - a[1]);
    const children = (page.topChildren ?? []).slice(0, 3);

    const header = el('header', { className: 'card__header' }, [
      el('span', { className: 'card__rank', text: `#${page.rank}`, attrs: { 'aria-label': `第 ${page.rank} 名` } }),
      el('div', { className: 'card__heading' }, [
        el('h2', { className: 'card__title' }, [externalLink(page.url, page.title || displayUrl(page.url))]),
        el('p', { className: 'card__url' }, [
          el('span', { text: displayUrl(page.url) }),
          fromExtendedSearch ? el('span', { className: 'badge', text: '網路搜尋' }) : null,
        ]),
      ]),
    ]);

    const hitList = hits.length === 0 ? null : el('ul', { className: 'tags', attrs: { 'aria-label': '命中詞' } },
      hits.map(([word, count]) => el('li', { className: 'tag', text: `${word} ×${count}` })));

    // 排名單位仍是根頁（計畫書第 12 頁）；子頁中分數最高的一頁直接放在卡片上，方便點到真正命中的內容
    const best = children[0];
    const bestChild = !best ? null : el('p', { className: 'card__best' }, [
      el('span', { className: 'card__best-label', text: '最相關子頁' }),
      externalLink(best.url, best.title || displayUrl(best.url), 'card__best-link'),
    ]);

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

    const { toggle, details } = this.#scoreDetails(page, childSection);

    const rankClass = [1, 2, 3].includes(Number(page.rank)) ? ` card--rank-${page.rank}` : '';
    return el('article', { className: `card${rankClass}` }, [
      header,
      hitList,
      bestChild,
      el('div', { className: 'card__actions' }, [toggle, google]),
      details,
    ]);
  }

  /**
   * 可展開的「分數明細」：預設收合，所有分數、百分比與比例條都只在展開後出現。
   * 收合時內容設為 inert，鍵盤與螢幕閱讀器都不會進到看不見的連結。
   */
  #scoreDetails(page, childSection) {
    const id = `score-details-${++detailsSerial}`;
    const {
      total, own, children, bonus, multiplier, ownPercent, childPercent, bonusPercent,
    } = scoreBreakdown(page);
    // 被扣分時各項不是總分的一部分，不標百分比
    const share = (percent) => (bonus < 0 ? '' : `（${percent}%）`);
    const factor = `×${Number(multiplier.toFixed(2))}`;
    const bonusText = bonus < 0
      ? `倍率扣分 ${factor}：−${formatPoints(-bonus)} 分`
      : `倍率加成 ${factor}：${bonus > 0 ? '+' : ''}${formatPoints(bonus)} 分${share(bonusPercent)}`;

    const summary = total === 0
      ? [el('p', { className: 'breakdown__empty', text: '無分數可分配' })]
      : [
        el('div', {
          className: 'breakdown__bar',
          attrs: { role: 'img', 'aria-label': `自身占 ${ownPercent}%，子頁貢獻占 ${childPercent}%，倍率加成占 ${bonusPercent}%` },
        }, [
          el('span', { className: 'breakdown__own' }),
          el('span', { className: 'breakdown__children' }),
          el('span', { className: 'breakdown__bonus' }),
        ]),
        el('ul', { className: 'breakdown__legend' }, [
          el('li', { className: 'breakdown__item breakdown__item--own', text: `自身 ${formatPoints(own)} 分${share(ownPercent)}` }),
          el('li', {
            className: 'breakdown__item breakdown__item--children',
            text: `子頁貢獻 ${formatPoints(children)} 分${share(childPercent)}`,
          }),
          el('li', { className: 'breakdown__item breakdown__item--bonus', text: bonusText }),
        ]),
        // 計分規則見 docs/plan/golden-cases.md：子頁打五折且有上限、每個關鍵字最多算 5 次
        el('p', {
          className: 'breakdown__note',
          text: '子頁分數以一半計入總分，合計最多算到和自身分數一樣多（至少計入最高分的一個子頁）；每個關鍵字最多算 5 次，命中次數顯示實際出現次數。倍率依搜尋意圖、網站與網路搜尋名次調整。',
        }),
      ];
    if (total > 0) {
      summary[0].children[0].style.width = `${ownPercent}%`;
      summary[0].children[1].style.width = `${childPercent}%`;
      summary[0].children[2].style.width = `${bonusPercent}%`;
    }

    const inner = el('div', { className: 'breakdown' }, [
      el('p', { className: 'breakdown__total', text: `總分 ${formatPoints(total)} 分` }),
      ...summary,
      childSection,
    ]);
    inner.inert = true;
    const details = el('div', { className: 'card__details', attrs: { id } }, [inner]);

    const toggle = el('button', {
      className: 'card__toggle',
      attrs: { type: 'button', 'aria-expanded': 'false', 'aria-controls': id },
    }, [
      el('span', { text: '分數明細' }),
      el('span', { className: 'card__toggle-icon', text: '▾', attrs: { 'aria-hidden': 'true' } }),
    ]);
    toggle.addEventListener('click', () => {
      const open = toggle.getAttribute('aria-expanded') !== 'true';
      toggle.setAttribute('aria-expanded', String(open));
      details.classList.toggle('is-open', open);
      inner.inert = !open;
    });
    return { toggle, details };
  }
}

// ---------- 探索面板 ----------

/** missing 欄位名稱 → 顯示給使用者的題目名稱 */
const FIELD_LABELS = { goal: '你想了解什麼', taiwanOnly: '是否只看台灣' };

class ExplorePanel {
  constructor({ panel, toggleButton }) {
    this.panel = panel;
    this.toggleButton = toggleButton;
    this.form = panel.querySelector('#explore-form');
    this.submitButton = panel.querySelector('#explore-submit');
    this.status = panel.querySelector('#explore-status');
    this.result = panel.querySelector('#explore-result');

    toggleButton.addEventListener('click', () => this.toggle());
    this.form.addEventListener('change', (e) => {
      if (e.target.name === 'goal') this.#updateVisibility();
      const field = e.target.closest('[data-field]');
      if (field) this.#clearMissing(field);
    });
    this.form.addEventListener('submit', (e) => {
      e.preventDefault();
      mediator.notify('explorePanel', Events.EXPLORE_SUBMIT, this.#buildRequest());
    });
  }

  toggle() {
    const open = this.panel.hidden;
    this.panel.hidden = !open;
    this.toggleButton.setAttribute('aria-expanded', String(open));
    if (open) this.form.querySelector('input[name="goal"]').focus();
  }

  #field(name) {
    return this.form.querySelector(`[data-field="${name}"]`);
  }

  #checked(name) {
    return this.form.querySelector(`input[name="${name}"]:checked`)?.value ?? null;
  }

  /** 只有選「追蹤展演」才問是否限定台灣；只有選「了解曲風」才問曲風。 */
  #updateVisibility() {
    const goal = this.#checked('goal');
    this.#field('taiwanOnly').hidden = goal !== 'live';
    this.#field('genre').hidden = goal !== 'style';
  }

  /** 組成合約 §5 的 RecommendRequest；沒回答的欄位送 null，交給後端判斷是否缺漏。 */
  #buildRequest() {
    const goal = this.#checked('goal');
    const taiwan = this.#checked('taiwanOnly');
    const genre = this.form.elements.genre.value.trim();
    const band = this.form.elements.band.value.trim();
    return {
      goal,
      taiwanOnly: goal === 'live' && taiwan !== null ? taiwan === 'true' : null,
      genre: goal === 'style' && genre ? genre : null,
      band: band || null,
    };
  }

  #clearMissing(field) {
    field.classList.remove('field--missing');
    field.removeAttribute('aria-invalid');
    const error = field.querySelector('.field__error');
    if (error) error.hidden = true;
  }

  #resetOutput() {
    this.form.querySelectorAll('[data-field]').forEach((f) => this.#clearMissing(f));
    this.status.replaceChildren();
    this.status.className = 'status';
    this.status.removeAttribute('role');
    this.result.replaceChildren();
    this.result.hidden = true;
  }

  showLoading() {
    this.#resetOutput();
    this.submitButton.disabled = true;
    this.status.classList.add('status--loading');
    appendAll(this.status, el('span', { className: 'spinner', attrs: { 'aria-hidden': 'true' } }),
      el('span', { text: '正在產生建議…' }));
  }

  showError(err) {
    this.#resetOutput();
    this.submitButton.disabled = false;
    this.status.classList.add('status--error');
    this.status.setAttribute('role', 'alert');
    appendAll(this.status, el('strong', { text: '無法取得建議：' }), el('span', { text: err?.message ?? '發生未知錯誤' }));
  }

  /** @param {{complete:boolean, missing:string[], suggestedKeywords:string[], suggestedQuery:string, explanation:string}} rec */
  showRecommendation(rec) {
    this.#resetOutput();
    this.submitButton.disabled = false;

    if (!rec?.complete) {
      const missing = rec?.missing ?? [];
      let firstInput = null;
      for (const name of missing) {
        const field = this.#field(name);
        if (!field) continue;
        field.hidden = false;
        field.classList.add('field--missing');
        field.setAttribute('aria-invalid', 'true');
        const error = field.querySelector('.field__error');
        if (error) error.hidden = false;
        firstInput ??= field.querySelector('input');
      }
      const names = missing.map((m) => FIELD_LABELS[m] ?? m).join('、');
      this.status.classList.add('status--error');
      this.status.setAttribute('role', 'alert');
      appendAll(this.status, el('strong', { text: '還差一點：' }),
        el('span', { text: names ? `請補答「${names}」後再送出。` : '請補答標示的題目後再送出。' }));
      firstInput?.focus();
      return;
    }

    const keywords = rec.suggestedKeywords ?? [];
    const query = rec.suggestedQuery ?? '';
    const applyButton = el('button', {
      className: 'btn btn--primary',
      text: '用這組關鍵字搜尋',
      attrs: { type: 'button' },
    });
    applyButton.disabled = query.trim() === '';
    applyButton.addEventListener('click', () => {
      mediator.notify('explorePanel', Events.RECOMMEND_APPLY, { query });
    });

    appendAll(this.result,
      el('h3', { text: '建議' }),
      rec.explanation ? el('p', { text: rec.explanation }) : null,
      keywords.length === 0 ? null : el('ul', { className: 'tags', attrs: { 'aria-label': '建議關鍵字' } },
        keywords.map((k) => el('li', { className: 'tag', text: k }))),
      el('p', {}, [el('span', { text: '建議查詢：' }), el('code', { className: 'recommend__query', text: query })]),
      applyButton,
    );
    this.result.hidden = false;
  }
}

// ---------- 舞台道具 ----------

/** 有專屬來源網頁的樂團（application.properties 的種子網址），點了一定查得到內容。 */
const FEATURED_BANDS = ['落日飛車', '草東沒有派對', '滅火器', '告五人', '大象體操'];
const SURPRISE_TOPICS = ['演唱會', '成名曲', '曲風'];

const pickRandom = (list) => list[Math.floor(Math.random() * list.length)];

/** 拍立得「今日樂團」每天換一團；錄音帶隨機組一個查詢。 */
class StageProps {
  constructor(root) {
    root.querySelector('[data-pick="surprise"]').addEventListener('click', () => {
      this.#pick(`${pickRandom(FEATURED_BANDS)} ${pickRandom(SURPRISE_TOPICS)}`);
    });
  }

  #pick(query) {
    mediator.notify('stageProps', Events.PICK_APPLY, { query });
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
  mediator.register('explorePanel', new ExplorePanel({
    panel: document.getElementById('explore-panel'),
    toggleButton: document.getElementById('explore-button'),
  }));

  mediator.register('stageProps', new StageProps(document.getElementById('stage-props')));

  if (viewControl.isMock) document.getElementById('mock-badge').hidden = false;
}

init();
