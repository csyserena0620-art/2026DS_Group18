/**
 * 頁首黑膠唱片：平時緩慢轉動；可以用滑鼠或手指按住拖曳來「撥動」唱片，
 * 放開後帶著慣性繼續轉，再慢慢回到原本的轉速。
 * 純裝飾元件，不和其他 UI 元件互動，所以不經過 mediator。負責人：E
 */

const BASE_SPEED = (100 / 3) * 6;   // 真實唱盤轉速 33⅓ RPM = 200 度／秒（約 1.8 秒一圈）
const FRICTION = 1.6;          // 放開後的減速係數（越大停得越快）
const MAX_SPEED = 1440;        // 撥動後的最高轉速（度／秒）
const STALE_MS = 120;          // 放開前停住超過這段時間，就視為沒有甩動

function initVinyl() {
  const svg = document.querySelector('.hero__vinyl');
  const disc = svg?.querySelector('.vinyl__disc');
  if (!svg || !disc) return;

  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
  // 唱片以 scaleX(-1) 鏡像顯示：螢幕上的順時針，在 SVG 座標中是逆時針
  const mirrored = () => getComputedStyle(svg).transform.startsWith('matrix(-1');

  let angle = 0;              // 螢幕上看到的角度（度，順時針為正）
  let speed = reduceMotion.matches ? 0 : BASE_SPEED;
  let dragging = false;
  let lastPointerAngle = 0;
  let lastMoveTime = 0;
  let dragVelocity = 0;
  let lastFrame = performance.now();

  const render = () => {
    disc.setAttribute('transform', `rotate(${mirrored() ? -angle : angle} 200 200)`);
  };

  /** 指標相對唱片中心的角度（度）。 */
  const pointerAngle = (event) => {
    const box = svg.getBoundingClientRect();
    const dx = event.clientX - (box.left + box.width / 2);
    const dy = event.clientY - (box.top + box.height / 2);
    return (Math.atan2(dy, dx) * 180) / Math.PI;
  };

  const tick = (now) => {
    const dt = Math.min(0.05, (now - lastFrame) / 1000);
    lastFrame = now;
    if (!dragging) {
      const target = reduceMotion.matches ? 0 : BASE_SPEED;
      speed = target + (speed - target) * Math.exp(-FRICTION * dt);
      angle = (angle + speed * dt) % 360;
      render();
    }
    requestAnimationFrame(tick);
  };

  disc.addEventListener('pointerdown', (event) => {
    dragging = true;
    try {
      disc.setPointerCapture(event.pointerId);   // 拖到唱片外也持續追蹤
    } catch {
      // 少數環境不支援時，仍可在唱片範圍內拖曳
    }
    svg.classList.add('is-dragging');
    lastPointerAngle = pointerAngle(event);
    lastMoveTime = performance.now();
    dragVelocity = 0;
    event.preventDefault();
  });

  disc.addEventListener('pointermove', (event) => {
    if (!dragging) return;
    const current = pointerAngle(event);
    let delta = current - lastPointerAngle;
    if (delta > 180) delta -= 360;     // 跨過 ±180° 時取最短方向
    if (delta < -180) delta += 360;
    lastPointerAngle = current;
    angle += delta;

    const now = performance.now();
    const dt = Math.max(1, now - lastMoveTime) / 1000;
    lastMoveTime = now;
    dragVelocity = 0.6 * dragVelocity + 0.4 * (delta / dt);   // 平滑化，避免抖動
    render();
  });

  const release = () => {
    if (!dragging) return;
    dragging = false;
    svg.classList.remove('is-dragging');
    if (performance.now() - lastMoveTime > STALE_MS) dragVelocity = 0;
    speed = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, dragVelocity));
  };
  disc.addEventListener('pointerup', release);
  disc.addEventListener('pointercancel', release);
  disc.addEventListener('lostpointercapture', release);

  render();
  requestAnimationFrame(tick);
}

initVinyl();
