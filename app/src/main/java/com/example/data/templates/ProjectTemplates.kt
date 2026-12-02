package com.example.data.templates

import com.example.data.model.ProjectTemplate

object ProjectTemplates {

    fun generateFiles(template: ProjectTemplate, projectName: String): Map<String, String> = when (template) {
        ProjectTemplate.HTML5_STARTER -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName</title>
  <link rel="stylesheet" href="css/style.css" />
</head>
<body>
  <main class="shell">
    <header class="hero">
      <span class="badge">LIVE WORKSPACE</span>
      <h1>$projectName</h1>
      <p>Edit HTML, CSS, and JavaScript right on your device with instant preview and DevTools console.</p>
    </header>

    <section class="card">
      <div class="metric-row">
        <div>
          <span class="label">Interactive Counter</span>
          <div id="count" class="value">0</div>
        </div>
        <div class="actions">
          <button id="decBtn" class="btn ghost">−</button>
          <button id="incBtn" class="btn primary">+ Increment</button>
        </div>
      </div>
      <div class="palette" id="palette"></div>
    </section>

    <section class="card">
      <h2>Quick Notes</h2>
      <div class="input-row">
        <input id="noteInput" type="text" placeholder="Add a quick build task..." />
        <button id="addNoteBtn" class="btn primary">Add</button>
      </div>
      <ul id="noteList" class="notes"></ul>
    </section>
  </main>

  <script src="js/main.js"></script>
</body>
</html>
            """.trimIndent(),
            "css/style.css" to """
:root {
  --bg: #0f1420;
  --surface: #182032;
  --border: #2a3652;
  --text: #eef2ff;
  --muted: #94a3b8;
  --accent: #38bdf8;
}

* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

body {
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
  background: radial-gradient(circle at top right, #1e293b, var(--bg) 60%);
  color: var(--text);
  min-height: 100vh;
  padding: 20px;
}

.shell {
  max-width: 640px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero {
  padding: 22px;
  border-radius: 18px;
  background: linear-gradient(135deg, rgba(56, 189, 248, 0.16), rgba(129, 140, 248, 0.12));
  border: 1px solid rgba(56, 189, 248, 0.35);
}

.badge {
  display: inline-block;
  font-size: 11px;
  letter-spacing: 1.4px;
  font-weight: 700;
  color: var(--accent);
  margin-bottom: 8px;
}

.hero h1 {
  font-size: 28px;
  margin-bottom: 6px;
}

.hero p {
  color: var(--muted);
  line-height: 1.5;
  font-size: 14px;
}

.card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: 18px;
}

.card h2 {
  font-size: 16px;
  margin-bottom: 12px;
}

.metric-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.label {
  display: block;
  font-size: 12px;
  color: var(--muted);
}

.value {
  font-size: 38px;
  font-weight: 800;
  color: var(--accent);
}

.actions, .input-row {
  display: flex;
  gap: 8px;
}

.btn {
  border: none;
  border-radius: 10px;
  padding: 10px 16px;
  font-weight: 600;
  font-size: 14px;
  cursor: pointer;
  transition: transform 0.12s ease;
}

.btn:active { transform: scale(0.96); }

.btn.primary {
  background: var(--accent);
  color: #082f49;
}

.btn.ghost {
  background: rgba(255, 255, 255, 0.08);
  color: var(--text);
}

input {
  flex: 1;
  background: #0f172a;
  border: 1px solid var(--border);
  color: var(--text);
  border-radius: 10px;
  padding: 10px 12px;
  font-size: 14px;
}

.notes {
  list-style: none;
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.notes li {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: rgba(15, 23, 42, 0.65);
  border: 1px solid var(--border);
  padding: 10px 12px;
  border-radius: 10px;
  font-size: 14px;
}

.palette {
  display: flex;
  gap: 8px;
  margin-top: 14px;
}

.swatch {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  border: 2px solid rgba(255, 255, 255, 0.2);
  cursor: pointer;
}
            """.trimIndent(),
            "js/main.js" to """
// Interactive Spck Studio Starter
let count = 0;
const countEl = document.getElementById('count');
const incBtn = document.getElementById('incBtn');
const decBtn = document.getElementById('decBtn');
const noteInput = document.getElementById('noteInput');
const addNoteBtn = document.getElementById('addNoteBtn');
const noteList = document.getElementById('noteList');
const palette = document.getElementById('palette');

const accents = ['#38bdf8', '#34d399', '#a78bfa', '#fb7185', '#fbbf24'];
const notes = ['Try editing css/style.css', 'Inspect logs in the JS Console'];

function renderNotes() {
  noteList.innerHTML = notes.map((note, idx) =>
    `<li><span>${'$'}{note}</span><button class="btn ghost" onclick="removeNote(${'$'}{idx})">✕</button></li>`
  ).join('');
}

window.removeNote = function(index) {
  notes.splice(index, 1);
  renderNotes();
  console.log('Removed note at index', index);
};

incBtn.addEventListener('click', () => {
  count++;
  countEl.textContent = count;
  console.log('Counter incremented ->', count);
});

decBtn.addEventListener('click', () => {
  count--;
  countEl.textContent = count;
  console.info('Counter decremented ->', count);
});

addNoteBtn.addEventListener('click', () => {
  const value = noteInput.value.trim();
  if (!value) return;
  notes.unshift(value);
  noteInput.value = '';
  renderNotes();
  console.log('Added note:', value);
});

accents.forEach((hex) => {
  const dot = document.createElement('button');
  dot.className = 'swatch';
  dot.style.background = hex;
  dot.onclick = () => {
    document.documentElement.style.setProperty('--accent', hex);
    console.log('Switched accent theme to', hex);
  };
  palette.appendChild(dot);
});

renderNotes();
console.log('$projectName initialized successfully!');
            """.trimIndent(),
            "README.md" to """
# $projectName

Welcome to **Spck Studio**!

## Features Included
- Multi-file syntax highlighting (HTML, CSS, JS, TS, JSX, JSON, Markdown, SVG)
- Built-in **Emmet** expansion (try typing `ul>li*3` and tapping ⚡)
- Live WebView preview with responsive viewports and integrated JS Console
- Local Git commits, branches, diff viewer, and GitHub sync

```js
console.log('Happy coding on mobile!');
```
            """.trimIndent()
        )

        ProjectTemplate.REACT_APP -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — React</title>
  <script crossorigin src="https://unpkg.com/react@18/umd/react.development.js"></script>
  <script crossorigin src="https://unpkg.com/react-dom@18/umd/react-dom.development.js"></script>
  <script src="https://unpkg.com/@babel/standalone/babel.min.js"></script>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <div id="root"></div>
  <script type="text/babel" src="App.jsx"></script>
</body>
</html>
            """.trimIndent(),
            "App.jsx" to """
const { useState } = React;

function App() {
  const [tasks, setTasks] = useState([
    { id: 1, text: 'Explore React JSX editing', done: true },
    { id: 2, text: 'Commit changes in Git panel', done: false }
  ]);
  const [draft, setDraft] = useState('');

  const addTask = () => {
    if (!draft.trim()) return;
    setTasks([{ id: Date.now(), text: draft.trim(), done: false }, ...tasks]);
    setDraft('');
    console.log('Added React task:', draft.trim());
  };

  const toggle = (id) => {
    setTasks(tasks.map(t => t.id === id ? { ...t, done: !t.done } : t));
  };

  return (
    <div className="container">
      <header>
        <span className="tag">REACT 18 + JSX</span>
        <h1>$projectName</h1>
      </header>

      <div className="composer">
        <input
          value={draft}
          onChange={e => setDraft(e.target.value)}
          placeholder="New component task..."
        />
        <button onClick={addTask}>Add</button>
      </div>

      <div className="list">
        {tasks.map(task => (
          <div key={task.id} className={task.done ? 'item done' : 'item'} onClick={() => toggle(task.id)}>
            <span>{task.done ? '✓' : '○'} {task.text}</span>
          </div>
        ))}
      </div>
    </div>
  );
}

ReactDOM.createRoot(document.getElementById('root')).render(<App />);
            """.trimIndent(),
            "style.css" to """
body {
  margin: 0;
  font-family: system-ui, sans-serif;
  background: #0d1117;
  color: #e6edf3;
  padding: 20px;
}
.container { max-width: 560px; margin: 0 auto; }
.tag { color: #61dafb; font-size: 12px; font-weight: 700; letter-spacing: 1px; }
h1 { margin: 6px 0 18px; }
.composer { display: flex; gap: 8px; margin-bottom: 16px; }
input {
  flex: 1; padding: 10px 12px; border-radius: 10px;
  border: 1px solid #30363d; background: #161b22; color: #fff;
}
button {
  padding: 10px 18px; border-radius: 10px; border: none;
  background: #61dafb; color: #0b192c; font-weight: 700; cursor: pointer;
}
.list { display: flex; flex-direction: column; gap: 8px; }
.item {
  padding: 12px 14px; border-radius: 12px; background: #161b22;
  border: 1px solid #30363d; cursor: pointer;
}
.item.done { opacity: 0.6; text-decoration: line-through; }
            """.trimIndent()
        )

        ProjectTemplate.VUE_APP -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — Vue 3</title>
  <script src="https://unpkg.com/vue@3/dist/vue.global.js"></script>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <div id="app" class="card">
    <span class="pill">VUE 3 COMPOSITION</span>
    <h1>{{ title }}</h1>
    <p class="count">{{ count }}</p>
    <div class="row">
      <button @click="count--">−1</button>
      <button class="primary" @click="increment">+1 Increment</button>
    </div>
  </div>
  <script src="app.js"></script>
</body>
</html>
            """.trimIndent(),
            "app.js" to """
const { createApp, ref } = Vue;

createApp({
  setup() {
    const title = ref('$projectName');
    const count = ref(1);
    const increment = () => {
      count.value++;
      console.log('Vue count:', count.value);
    };
    return { title, count, increment };
  }
}).mount('#app');
            """.trimIndent(),
            "style.css" to """
body {
  background: #0f172a; color: #f8fafc; font-family: system-ui, sans-serif;
  display: grid; place-items: center; min-height: 100vh; margin: 0; padding: 20px;
}
.card {
  width: 100%; max-width: 420px; background: #1e293b;
  border: 1px solid #334155; border-radius: 20px; padding: 24px; text-align: center;
}
.pill { color: #42b883; font-size: 12px; font-weight: 700; letter-spacing: 1px; }
.count { font-size: 56px; font-weight: 800; color: #42b883; margin: 16px 0; }
.row { display: flex; gap: 10px; justify-content: center; }
button {
  padding: 10px 20px; border-radius: 10px; border: none;
  background: #334155; color: #fff; font-weight: 700; cursor: pointer;
}
button.primary { background: #42b883; color: #052e16; }
            """.trimIndent()
        )

        ProjectTemplate.TYPESCRIPT -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — TypeScript</title>
  <script src="https://unpkg.com/typescript@5.5.4/lib/typescript.js"></script>
  <style>
    body { font-family: system-ui, sans-serif; background: #111827; color: #f3f4f6; padding: 24px; }
    .box { background: #1f2937; border: 1px solid #374151; padding: 18px; border-radius: 14px; }
    code { color: #60a5fa; }
  </style>
</head>
<body>
  <h1>TypeScript Sandbox</h1>
  <div id="output" class="box">Compiling main.ts...</div>
  <script>
    fetch('main.ts').then(r => r.text()).then(src => {
      const js = ts.transpileModule(src, { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText;
      eval(js);
    });
  </script>
</body>
</html>
            """.trimIndent(),
            "main.ts" to """
interface Developer {
  name: string;
  role: string;
  languages: string[];
}

const profile: Developer = {
  name: '$projectName',
  role: 'Mobile Web Engineer',
  languages: ['TypeScript', 'HTML5', 'CSS3']
};

function renderSummary(dev: Developer): string {
  return `<strong>${'$'}{dev.name}</strong> — ${'$'}{dev.role}<br/>Stack: ${'$'}{dev.languages.join(', ')}`;
}

const el = document.getElementById('output');
if (el) {
  el.innerHTML = renderSummary(profile);
}
console.log('Compiled TypeScript profile:', profile);
            """.trimIndent(),
            "tsconfig.json" to """
{
  "compilerOptions": {
    "target": "ES2020",
    "strict": true,
    "module": "ESNext"
  }
}
            """.trimIndent()
        )

        ProjectTemplate.TAILWIND -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — Tailwind</title>
  <script src="https://cdn.tailwindcss.com"></script>
</head>
<body class="bg-slate-950 text-slate-100 min-h-screen p-6">
  <div class="max-w-xl mx-auto space-y-6">
    <div class="p-6 rounded-2xl bg-gradient-to-br from-sky-500/20 to-indigo-500/20 border border-sky-400/30">
      <span class="text-xs font-bold uppercase tracking-widest text-sky-400">Tailwind CSS</span>
      <h1 class="text-3xl font-extrabold mt-2">$projectName</h1>
      <p class="text-slate-300 mt-2 text-sm">Utility-first responsive design running live inside Spck Studio.</p>
    </div>
    <div class="grid grid-cols-2 gap-4">
      <div class="p-4 rounded-xl bg-slate-900 border border-slate-800">
        <div class="text-2xl font-bold text-emerald-400">99.9%</div>
        <div class="text-xs text-slate-400 mt-1">Uptime Score</div>
      </div>
      <div class="p-4 rounded-xl bg-slate-900 border border-slate-800">
        <div class="text-2xl font-bold text-violet-400">60 FPS</div>
        <div class="text-xs text-slate-400 mt-1">Smooth Render</div>
      </div>
    </div>
  </div>
</body>
</html>
            """.trimIndent()
        )

        ProjectTemplate.BOOTSTRAP -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en" data-bs-theme="dark">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — Bootstrap 5</title>
  <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet" />
</head>
<body class="bg-body-tertiary">
  <nav class="navbar navbar-dark bg-dark px-3 mb-4">
    <span class="navbar-brand fw-bold">$projectName</span>
    <span class="badge text-bg-primary">Bootstrap 5</span>
  </nav>
  <div class="container">
    <div class="row g-3">
      <div class="col-12 col-md-6">
        <div class="card shadow-sm">
          <div class="card-body">
            <h5 class="card-title">Responsive Grid</h5>
            <p class="card-text text-secondary">Resize the preview viewport between Mobile, Tablet, and Desktop to test breakpoints.</p>
            <button class="btn btn-primary btn-sm" onclick="console.log('Bootstrap action clicked')">Trigger Log</button>
          </div>
        </div>
      </div>
      <div class="col-12 col-md-6">
        <div class="card shadow-sm">
          <div class="card-body">
            <h5 class="card-title">Dark Theme Ready</h5>
            <p class="card-text text-secondary">Uses native Bootstrap 5.3 color modes with zero build step.</p>
          </div>
        </div>
      </div>
    </div>
  </div>
</body>
</html>
            """.trimIndent()
        )

        ProjectTemplate.CANVAS_LAB -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName — Canvas 2D</title>
  <style>
    html, body { margin: 0; overflow: hidden; background: #090d16; }
    canvas { display: block; width: 100vw; height: 100vh; }
    .hud {
      position: fixed; top: 14px; left: 14px; color: #e2e8f0;
      font: 600 13px system-ui; background: rgba(15, 23, 42, 0.72);
      padding: 8px 12px; border-radius: 10px; border: 1px solid rgba(56,189,248,0.3);
    }
  </style>
</head>
<body>
  <div class="hud">Tap or drag to spawn glowing particles</div>
  <canvas id="stage"></canvas>
  <script src="sketch.js"></script>
</body>
</html>
            """.trimIndent(),
            "sketch.js" to """
const canvas = document.getElementById('stage');
const ctx = canvas.getContext('2d');
let w = canvas.width = window.innerWidth;
let h = canvas.height = window.innerHeight;
const particles = [];
const colors = ['#38bdf8', '#818cf8', '#34d399', '#f472b6'];

window.addEventListener('resize', () => {
  w = canvas.width = window.innerWidth;
  h = canvas.height = window.innerHeight;
});

function spawn(x, y, count = 12) {
  for (let i = 0; i < count; i++) {
    const angle = Math.random() * Math.PI * 2;
    const speed = 1 + Math.random() * 4;
    particles.push({
      x, y,
      vx: Math.cos(angle) * speed,
      vy: Math.sin(angle) * speed,
      r: 2 + Math.random() * 4,
      life: 1,
      color: colors[Math.floor(Math.random() * colors.length)]
    });
  }
}

canvas.addEventListener('pointerdown', e => spawn(e.clientX, e.clientY, 20));
canvas.addEventListener('pointermove', e => { if (e.buttons) spawn(e.clientX, e.clientY, 4); });

spawn(w / 2, h / 2, 40);

function tick() {
  ctx.fillStyle = 'rgba(9, 13, 22, 0.2)';
  ctx.fillRect(0, 0, w, h);
  for (let i = particles.length - 1; i >= 0; i--) {
    const p = particles[i];
    p.x += p.vx;
    p.y += p.vy;
    p.life -= 0.015;
    if (p.life <= 0) { particles.splice(i, 1); continue; }
    ctx.globalAlpha = p.life;
    ctx.fillStyle = p.color;
    ctx.beginPath();
    ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.globalAlpha = 1;
  requestAnimationFrame(tick);
}
tick();
            """.trimIndent()
        )

        ProjectTemplate.MARKDOWN_DOCS -> mapOf(
            "README.md" to """
# $projectName

> Live Markdown documentation rendered right inside **Spck Studio**.

## Quick Overview
- **Live Preview**: Tap the green Play button to render styled Markdown.
- **Syntax Highlighting**: Supports headings, lists, links, and fenced code blocks.

### Example Code Block
```javascript
const greet = (name) => `Hello, ${'$'}{name}!`;
console.log(greet('Spck Studio'));
```

### Checklist
- [x] Create Markdown project
- [x] Edit headings and lists
- [ ] Export project as ZIP or push to GitHub
            """.trimIndent()
        )

        ProjectTemplate.SVG_STUDIO -> mapOf(
            "graphic.svg" to """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 320" width="320" height="320">
  <defs>
    <linearGradient id="glow" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#38bdf8" />
      <stop offset="100%" stop-color="#818cf8" />
    </linearGradient>
  </defs>
  <rect width="320" height="320" rx="48" fill="#141824" />
  <circle cx="160" cy="160" r="105" fill="none" stroke="url(#glow)" stroke-width="6" stroke-dasharray="18 10">
    <animateTransform attributeName="transform" type="rotate" from="0 160 160" to="360 160 160" dur="14s" repeatCount="indefinite" />
  </circle>
  <path d="M118 122 L76 160 L118 198 M202 122 L244 160 L202 198 M174 108 L146 212"
        fill="none" stroke="url(#glow)" stroke-width="14" stroke-linecap="round" stroke-linejoin="round" />
</svg>
            """.trimIndent()
        )

        ProjectTemplate.BLANK -> mapOf(
            "index.html" to """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$projectName</title>
</head>
<body>
  <h1>$projectName</h1>
</body>
</html>
            """.trimIndent()
        )
    }
}
