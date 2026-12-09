/**
 * 歡迎區的吉他：可以撥弦。
 * - 滑鼠或手指「劃過」某條弦 → 那條弦震動並發出聲音；快速掃過六條就是刷弦
 * - 點一下 → 撥離游標最近的那條弦
 * 聲音用 Karplus-Strong 撥弦演算法即時合成（不需要音檔）。瀏覽器規定網頁要等使用者
 * 點擊或按鍵後才能發聲，所以在那之前只有震動、沒有聲音。
 * 純裝飾元件，不和其他 UI 元件互動，所以不經過 mediator。負責人：E
 */

const TOP = 0;               // 弦的上端（SVG 座標）
const BOTTOM = 216;          // 弦的下端（琴橋）
const MID = (TOP + BOTTOM) / 2;
const AMPLITUDE = 5;         // 撥弦時中段的最大位移（SVG 單位）
const DECAY = 0.45;          // 震幅衰減的時間常數（秒）
const VISUAL_HZ = 11;        // 畫面上的震動頻率（真實頻率太快，螢幕看不出來）
const VOLUME = 0.22;

// 不支援 navigator.userActivation 的瀏覽器，用自己的旗標記錄使用者是否點擊／按鍵過
let userHasInteracted = false;
for (const type of ['pointerdown', 'keydown']) {
  document.addEventListener(type, () => { userHasInteracted = true; }, { capture: true, once: true });
}
const hasUserActivation = () => navigator.userActivation?.hasBeenActive ?? userHasInteracted;

class PluckSynth {
  #ctx = null;
  #buffers = new Map();

  /** 只有在使用者互動過之後才建立 AudioContext，避免被瀏覽器擋下或突然發聲。 */
  #context() {
    if (!this.#ctx) {
      const AudioCtx = window.AudioContext ?? window.webkitAudioContext;
      if (!AudioCtx || !hasUserActivation()) return null;
      this.#ctx = new AudioCtx();
    }
    if (this.#ctx.state === 'suspended') this.#ctx.resume();
    return this.#ctx;
  }

  /** Karplus-Strong：一段隨機雜訊在延遲線中反覆平均，就會變成像撥弦的聲音。 */
  #buffer(ctx, freq) {
    if (this.#buffers.has(freq)) return this.#buffers.get(freq);
    const rate = ctx.sampleRate;
    const length = Math.floor(rate * 1.8);
    const period = Math.max(2, Math.round(rate / freq));
    const ring = new Float32Array(period);
    for (let i = 0; i < period; i++) ring[i] = Math.random() * 2 - 1;

    const buffer = ctx.createBuffer(1, length, rate);
    const out = buffer.getChannelData(0);
    let index = 0;
    for (let i = 0; i < length; i++) {
      const next = (index + 1) % period;
      const value = ring[index];
      out[i] = value;
      ring[index] = 0.996 * 0.5 * (value + ring[next]);
      index = next;
    }
    this.#buffers.set(freq, buffer);
    return buffer;
  }

  play(freq) {
    const ctx = this.#context();
    if (!ctx) return;
    const source = ctx.createBufferSource();
    source.buffer = this.#buffer(ctx, freq);
    const tone = ctx.createBiquadFilter();
    tone.type = 'lowpass';
    tone.frequency.value = 3200;
    const gain = ctx.createGain();
    gain.gain.value = VOLUME;
    source.connect(tone).connect(gain).connect(ctx.destination);
    source.start();
  }
}

function initGuitar() {
  const svg = document.querySelector('.welcome__guitar');
  if (!svg) return;
  const synth = new PluckSynth();
  const strings = [...svg.querySelectorAll('.welcome__strings path')].map((el) => ({
    el,
    x: Number(el.dataset.x),
    freq: Number(el.dataset.freq),
    pluckedAt: -Infinity,
    direction: 1,
  }));

  let running = false;
  let lastPoint = null;   // 上一次指標位置（SVG 座標），用來判斷是否劃過弦

  const toSvg = (event) => {
    const matrix = svg.getScreenCTM();
    if (!matrix) return null;
    const point = new DOMPoint(event.clientX, event.clientY).matrixTransform(matrix.inverse());
    return { x: point.x, y: point.y };
  };

  const draw = (now) => {
    let active = false;
    for (const s of strings) {
      const t = (now - s.pluckedAt) / 1000;
      const amp = AMPLITUDE * Math.exp(-t / DECAY);
      let offset = 0;
      if (amp > 0.05) {
        offset = s.direction * amp * Math.cos(2 * Math.PI * VISUAL_HZ * t);
        active = true;
      }
      // 二次貝茲曲線的控制點位移 2 倍，曲線中段剛好位移 offset
      s.el.setAttribute('d', `M${s.x} ${TOP} Q${(s.x + 2 * offset).toFixed(2)} ${MID} ${s.x} ${BOTTOM}`);
    }
    if (active) {
      requestAnimationFrame(draw);
    } else {
      running = false;
    }
  };

  const pluck = (s, direction) => {
    s.pluckedAt = performance.now();
    s.direction = direction;
    synth.play(s.freq);
    if (!running) {
      running = true;
      requestAnimationFrame(draw);
    }
  };

  svg.addEventListener('pointermove', (event) => {
    const point = toSvg(event);
    if (!point) return;
    if (lastPoint && point.y >= TOP && point.y <= BOTTOM) {
      const [from, to] = [lastPoint.x, point.x];
      for (const s of strings) {
        const crossed = (from < s.x && to >= s.x) || (from > s.x && to <= s.x);
        if (crossed) pluck(s, to > from ? 1 : -1);
      }
    }
    lastPoint = point;
  });
  svg.addEventListener('pointerleave', () => { lastPoint = null; });

  svg.addEventListener('pointerdown', (event) => {
    const point = toSvg(event);
    if (!point || point.y < TOP || point.y > BOTTOM) return;
    const nearest = strings.reduce((a, b) => (Math.abs(b.x - point.x) < Math.abs(a.x - point.x) ? b : a));
    if (Math.abs(nearest.x - point.x) <= 12) pluck(nearest, 1);
    lastPoint = point;
  });
}

initGuitar();
