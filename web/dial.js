// The dial of the start page: hold the button to speed up. The hill behind it is the speed of the last seconds.
(() => {
  const svg = document.querySelector(".dial svg");
  if (!svg) return;
  const ring = svg.querySelector(".ring"), number = svg.querySelector(".now"), most = svg.querySelector(".max");
  const push = svg.querySelector(".push"), near = document.querySelector(".wave .near");
  const decimal = document.documentElement.lang === "de" ? "," : ".";
  const calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const TOP = 63, HALF = 112, POINTS = 90;
  const ACCENT = "#D8C2FF", DIM = "#5C4A78", MARK = "#FFB59B";
  let style = "rotating", speed = 0, max = 0, held = false, touched = false, last = 0, clock = 0, saved = 0, frame = 0;
  const past = Array.from({ length: POINTS }, (_, i) => 0.42 + 0.26 * Math.sin(i / 9) + 0.14 * Math.sin(i / 4.1));
  speed = past[POINTS - 1] * 70;

  const at = (r, d) => [100 + r * Math.sin(d * Math.PI / 180), 100 - r * Math.cos(d * Math.PI / 180)].map((v) => v.toFixed(2));
  const line = (a, b, d, color, width) => {
    const [x1, y1] = at(a, d), [x2, y2] = at(b, d);
    return `<line x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}" stroke="${color}" stroke-width="${width}" stroke-linecap="round"/>`;
  };
  const arc = (r, a, b, color) => {
    const [x1, y1] = at(r, a), [x2, y2] = at(r, b);
    return `<path d="M${x1} ${y1}A${r} ${r} 0 ${b - a > 180 ? 1 : 0} 1 ${x2} ${y2}" fill="none" stroke="${color}" stroke-width="11" stroke-linecap="round"/>`;
  };
  const label = (value, r, d) => {
    const [x, y] = at(r, d);
    return `<text x="${x}" y="${(+y + 3.6).toFixed(1)}" font-size="10" font-weight="450" fill="#FFF" text-anchor="middle">${value}</text>`;
  };

  function draw() {
    let out = "";
    if (style === "rotating") {
      for (let i = -30; i <= 90; i++) {
        const d = (i - speed) * 4.4;
        if (Math.abs(d) > HALF) continue;
        const big = i % 10 === 0 && i >= 0;
        out += line(84, big ? 73 : 78, d, i < 0 ? "#2E2540" : d <= 0 ? ACCENT : DIM, big ? 3.4 : 1.7);
        if (big && Math.abs(d) > 9 && Math.abs(d) < 106) out += label(i, 63, d);
      }
      const d = (max - speed) * 4.4;
      if (max > 0 && d > 1 && d < HALF) out += line(84, 70, d, MARK, 4.4);
      out += line(88, 69, 0, MARK, 4);
    } else {
      const angle = (v) => -HALF + 2 * HALF * Math.min(1, v / 70);
      if (style === "arc") {
        if (angle(speed) + 11 < HALF) out += arc(80, angle(speed) + 11, HALF, DIM);
        out += arc(80, -HALF, Math.max(angle(speed), -HALF + 0.1), ACCENT);
        if (max > speed + 1) out += line(83, 77, angle(max), MARK, 4.4);
      } else {
        for (let i = 0; i <= 70; i += 2) {
          const big = i % 10 === 0;
          out += line(84, big ? 73 : 78, angle(i), i <= speed ? ACCENT : DIM, big ? 3.4 : 1.7);
          if (big) out += label(i, 62, angle(i));
        }
        if (max > speed + 1) out += line(84, 70, angle(max), MARK, 4.4);
        out += line(45, 82, angle(speed), MARK, 5);
      }
    }
    ring.innerHTML = out;
    number.textContent = Math.round(speed);
    most.textContent = max.toFixed(1).replace(".", decimal);
  }

  // [part]: how much of the way to the next point has passed, so that the hill glides.
  function wave(part = 0) {
    const step = 1200 / (POINTS - 4), x = (i) => (i - 1 - part) * step, y = (i) => 372 - 285 * past[i];
    let d = `M${x(0).toFixed(1)} 400L${x(0).toFixed(1)} ${y(0).toFixed(1)}`;
    for (let i = 1; i < POINTS - 1; i++) {
      d += `Q${x(i).toFixed(1)} ${y(i).toFixed(1)} ${((x(i) + x(i + 1)) / 2).toFixed(1)} ${((y(i) + y(i + 1)) / 2).toFixed(1)}`;
    }
    near.setAttribute("d", d + "V400Z");
  }

  function tick(now) {
    const dt = Math.min(0.05, (now - last) / 1000 || 0);
    last = now;
    clock += dt;
    // Until someone presses, it rides by itself.
    const aim = held ? TOP + 3 * Math.sin(clock * 2) : touched ? 0 : 34 + 17 * Math.sin(clock * 0.55) + 6 * Math.sin(clock * 1.7);
    speed += (aim - speed) * dt * (held ? 0.9 : 0.75);
    if (speed < 0.05) speed = 0;
    max = Math.max(max, speed);
    if (clock - saved > 0.09) {
      saved = Math.max(saved + 0.09, clock - 0.09);
      past.push(speed / 70);
      past.shift();
    }
    wave(Math.min(1, (clock - saved) / 0.09));
    draw();
    // With reduced motion it moves only after a press, until it stands again.
    if (!calm || held || speed > 0.3) frame = requestAnimationFrame(tick);
  }

  const press = (on) => (event) => {
    if (event.type.startsWith("key")) {
      if (event.key !== " " && event.key !== "Enter") return;
      event.preventDefault();
    }
    if (on && !touched) { touched = true; max = speed; }
    held = on;
    if (on && calm) { cancelAnimationFrame(frame); last = performance.now(); frame = requestAnimationFrame(tick); }
    push.setAttribute("aria-pressed", on);
  };
  push.addEventListener("pointerdown", (event) => { push.setPointerCapture(event.pointerId); press(true)(event); });
  for (const name of ["pointerup", "pointercancel", "lostpointercapture", "keyup", "blur"]) push.addEventListener(name, press(false));
  push.addEventListener("keydown", press(true));
  push.addEventListener("contextmenu", (event) => event.preventDefault());

  const buttons = document.querySelectorAll(".styles button");
  buttons.forEach((button) => button.addEventListener("click", () => {
    style = button.dataset.style;
    buttons.forEach((b) => b.setAttribute("aria-pressed", b === button));
    draw();
  }));

  if (calm) {
    speed = 47;
    max = 63.2;
    draw();
    wave();
    return;
  }
  new IntersectionObserver(([entry]) => {
    cancelAnimationFrame(frame);
    if (entry.isIntersecting) { last = performance.now(); frame = requestAnimationFrame(tick); }
  }).observe(svg);
})();
