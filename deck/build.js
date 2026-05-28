// BuggyCode.in mentor pitch deck — 5 slides, dark violet/neon aesthetic that
// echoes the actual product UI.
const pptxgen = require("pptxgenjs");

const pres = new pptxgen();
pres.layout = "LAYOUT_WIDE"; // 13.3" × 7.5"
pres.title = "BuggyCode.in — AI Code Review + Fix Agent";
pres.author = "BuggyCode.in";

const W = 13.333;
const H = 7.5;

// -------------------- Palette --------------------
const C = {
  bg:        "0a0618",   // very deep indigo
  bg2:       "120a30",
  card:      "1a0e3d",
  card2:     "201246",
  border:    "342060",
  borderHi:  "5b3aa8",
  ink:       "f5f1ff",
  ink2:      "c5bfe4",
  ink3:      "8a84b0",
  ink4:      "5a5680",
  violet:    "a78bfa",
  violetD:   "7c3aed",
  pink:      "ec4899",
  cyan:      "22d3ee",
  amber:     "fbbf24",
  good:      "34d399",
  warn:      "fb923c",
  bad:       "f87171",
  crit:      "ef4444",
};

const FONT_HEAD = "Arial Black";
const FONT_BODY = "Calibri";
const FONT_MONO = "Consolas";

const sh = () => ({ type: "outer", blur: 18, offset: 5, angle: 90, color: "000000", opacity: 0.5 });

// -------------------- Helpers --------------------
function fillBg(s, color = C.bg) {
  s.background = { color };
}

// A subtle "aurora glow" — two large soft-edge ovals at low opacity
function aurora(s) {
  s.addShape(pres.shapes.OVAL, {
    x: -2, y: -2.5, w: 8, h: 7,
    fill: { color: C.violetD, transparency: 78 },
    line: { type: "none" },
  });
  s.addShape(pres.shapes.OVAL, {
    x: W - 5, y: H - 4.5, w: 8, h: 7,
    fill: { color: C.pink, transparency: 82 },
    line: { type: "none" },
  });
}

function pill(s, x, y, w, h, opts) {
  s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
    x, y, w, h,
    fill: opts.fill || { color: C.card },
    line: opts.line || { color: C.border, width: 0.75 },
    rectRadius: h / 2,
  });
  if (opts.dot) {
    s.addShape(pres.shapes.OVAL, {
      x: x + 0.18, y: y + (h / 2) - 0.06, w: 0.12, h: 0.12,
      fill: { color: opts.dot },
      line: { type: "none" },
    });
  }
  s.addText(opts.text, {
    x: x + (opts.dot ? 0.38 : 0.22),
    y, w: w - (opts.dot ? 0.56 : 0.44), h,
    fontFace: opts.mono ? FONT_MONO : FONT_BODY,
    fontSize: opts.size || 11,
    color: opts.color || C.ink2,
    bold: opts.bold || false,
    valign: "middle",
    align: opts.align || "left",
    margin: 0,
  });
}

function card(s, x, y, w, h, accent) {
  s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
    x, y, w, h,
    fill: { color: C.card },
    line: { color: C.border, width: 0.75 },
    rectRadius: 0.18,
    shadow: sh(),
  });
  if (accent) {
    // 2pt gradient-feeling accent line at the top
    s.addShape(pres.shapes.RECTANGLE, {
      x: x + 0.18, y: y, w: w - 0.36, h: 0.05,
      fill: { color: accent },
      line: { type: "none" },
    });
  }
}

function chip(s, x, y, w, h, text, fill, color) {
  s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
    x, y, w, h,
    fill: { color: fill },
    line: { type: "none" },
    rectRadius: h / 2,
  });
  s.addText(text, {
    x, y, w, h,
    fontFace: FONT_BODY, fontSize: 10, bold: true,
    color: color || C.ink, valign: "middle", align: "center", margin: 0,
    charSpacing: 1.5,
  });
}

function severityBadge(s, x, y, label, fill, color) {
  chip(s, x, y, 0.95, 0.32, label, fill, color);
}

// Footer (everywhere except title slide)
function footer(s, idx) {
  s.addShape(pres.shapes.RECTANGLE, {
    x: 0, y: H - 0.42, w: W, h: 0.02,
    fill: { color: C.border, transparency: 30 },
    line: { type: "none" },
  });
  s.addText([
    { text: "BuggyCode", options: { bold: true, color: C.ink2 } },
    { text: ".in", options: { color: C.violet, bold: true } },
    { text: "   ·   AI Code Review + Fix Agent", options: { color: C.ink3 } },
  ], {
    x: 0.6, y: H - 0.4, w: 6, h: 0.32,
    fontFace: FONT_BODY, fontSize: 10, valign: "middle", margin: 0,
  });
  s.addText(`${idx} / 5`, {
    x: W - 1.2, y: H - 0.4, w: 0.6, h: 0.32,
    fontFace: FONT_MONO, fontSize: 10, color: C.ink3,
    valign: "middle", align: "right", margin: 0,
  });
}

// =====================================================================
// SLIDE 1 — Title / Value prop
// =====================================================================
{
  const s = pres.addSlide();
  fillBg(s);
  aurora(s);

  // Status pill top-left
  pill(s, 0.6, 0.6, 3.7, 0.42, {
    dot: C.good, text: "Powered by Gemini 2.5 · Spring Boot 3.3 · Java 17",
    color: C.ink2, size: 11,
  });

  // Brand mark + name (logo block: violet→pink filled square)
  s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
    x: 0.6, y: 1.7, w: 1.05, h: 1.05,
    fill: { color: C.violetD },
    line: { type: "none" }, rectRadius: 0.22,
    shadow: sh(),
  });
  s.addShape(pres.shapes.OVAL, {
    x: 0.78, y: 1.88, w: 0.7, h: 0.7,
    fill: { color: C.pink, transparency: 30 },
    line: { type: "none" },
  });
  s.addText("BC", {
    x: 0.6, y: 1.7, w: 1.05, h: 1.05,
    fontFace: FONT_HEAD, fontSize: 38, bold: true, color: C.ink,
    valign: "middle", align: "center", margin: 0,
  });

  // Title (two-line, mixed color)
  s.addText([
    { text: "BuggyCode", options: { color: C.ink, bold: true } },
    { text: ".in", options: { color: C.pink, bold: true } },
  ], {
    x: 1.85, y: 1.78, w: 8, h: 1.1,
    fontFace: FONT_HEAD, fontSize: 64, valign: "middle", margin: 0,
    charSpacing: -2,
  });

  // Tagline
  s.addText("Find the bugs before they find you.", {
    x: 0.6, y: 3.05, w: 12, h: 0.65,
    fontFace: FONT_HEAD, fontSize: 32, color: C.violet, bold: true,
    valign: "top", margin: 0, charSpacing: -1,
  });

  // Subtitle
  s.addText(
    "An AI agent that reviews code at snippet, file and project scale — then patches the critical issues it finds and ships the fix back to disk, git, or a downloadable zip.",
    {
      x: 0.6, y: 3.85, w: 12, h: 1.05,
      fontFace: FONT_BODY, fontSize: 18, color: C.ink2,
      valign: "top", margin: 0,
    }
  );

  // Three "what it can do" tiles
  const tiles = [
    { t: "SNIPPET REVIEW",    s: "Paste · review · severity-ranked findings",    fill: C.cyan,  c: C.bg },
    { t: "WHOLE-PROJECT",     s: "Folder · Git URL · Zip · architecture review", fill: C.violet, c: C.bg },
    { t: "AGENT FIX + APPLY", s: "Patch CRITICAL/HIGH · save · push · download", fill: C.pink,  c: C.ink },
  ];
  const tileY = 5.4, tileH = 1.1, tileW = 3.95, gap = 0.15;
  let tx = 0.6;
  tiles.forEach((t) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
      x: tx, y: tileY, w: tileW, h: tileH,
      fill: { color: C.card },
      line: { color: C.border, width: 0.75 },
      rectRadius: 0.16,
      shadow: sh(),
    });
    s.addShape(pres.shapes.RECTANGLE, {
      x: tx + 0.18, y: tileY, w: tileW - 0.36, h: 0.05,
      fill: { color: t.fill }, line: { type: "none" },
    });
    s.addText(t.t, {
      x: tx + 0.28, y: tileY + 0.22, w: tileW - 0.56, h: 0.4,
      fontFace: FONT_HEAD, fontSize: 14, color: t.fill, bold: true,
      valign: "middle", margin: 0, charSpacing: 2,
    });
    s.addText(t.s, {
      x: tx + 0.28, y: tileY + 0.6, w: tileW - 0.56, h: 0.45,
      fontFace: FONT_BODY, fontSize: 12, color: C.ink2,
      valign: "middle", margin: 0,
    });
    tx += tileW + gap;
  });

  // Page marker bottom-right
  s.addText("Mentor Pitch · 2026", {
    x: W - 3, y: H - 0.5, w: 2.7, h: 0.35,
    fontFace: FONT_MONO, fontSize: 10, color: C.ink3, valign: "middle",
    align: "right", margin: 0,
  });
}

// =====================================================================
// SLIDE 2 — Features overview
// =====================================================================
{
  const s = pres.addSlide();
  fillBg(s);

  // Title
  s.addText("Two modes. One agent. Total coverage.", {
    x: 0.6, y: 0.5, w: 12, h: 0.6,
    fontFace: FONT_HEAD, fontSize: 28, color: C.ink, bold: true,
    valign: "middle", margin: 0, charSpacing: -0.5,
  });
  s.addText("WHAT IT DOES", {
    x: 0.6, y: 0.18, w: 6, h: 0.3,
    fontFace: FONT_BODY, fontSize: 10, color: C.violet, bold: true,
    margin: 0, charSpacing: 3,
  });

  // 3-column cards
  const cols = [
    {
      title: "Snippet Review",
      accent: C.cyan,
      tagline: "Paste-and-go",
      bullets: [
        "Drag/drop or paste any code",
        "17+ languages auto-detected",
        "Severity-ranked findings with line numbers",
        "1-10 score · positives · suggestions",
        "Review history kept in local storage",
      ],
    },
    {
      title: "Whole-Project Review",
      accent: C.violet,
      tagline: "Three ingest modes",
      bullets: [
        "Local folder · Git URL · Zip upload",
        "Per-file review with score & issues",
        "Architecture: style, patterns, layering",
        "Project health (1-10) + top suggestions",
        "Cross-cutting risks called out",
      ],
    },
    {
      title: "AI Fix Agent",
      accent: C.pink,
      tagline: "Actually patches the code",
      bullets: [
        "Fixes CRITICAL + HIGH findings",
        "Preserves unrelated logic & API",
        "Side-by-side diff in modal",
        "Snippet → 'Apply to editor'",
        "Project → 3 destinations (next slide)",
      ],
    },
  ];

  const cardY = 1.4, cardH = 5.0;
  const cardW = (W - 0.6 * 2 - 0.3 * 2) / 3;
  cols.forEach((col, i) => {
    const cx = 0.6 + (cardW + 0.3) * i;
    card(s, cx, cardY, cardW, cardH, col.accent);

    // Accent dot
    s.addShape(pres.shapes.OVAL, {
      x: cx + 0.4, y: cardY + 0.3, w: 0.3, h: 0.3,
      fill: { color: col.accent }, line: { type: "none" },
    });

    // Title
    s.addText(col.title, {
      x: cx + 0.85, y: cardY + 0.22, w: cardW - 1.1, h: 0.45,
      fontFace: FONT_HEAD, fontSize: 19, color: C.ink, bold: true,
      valign: "middle", margin: 0,
    });
    // Tagline
    s.addText(col.tagline.toUpperCase(), {
      x: cx + 0.4, y: cardY + 0.7, w: cardW - 0.8, h: 0.28,
      fontFace: FONT_BODY, fontSize: 10, color: col.accent, bold: true,
      margin: 0, charSpacing: 2.5,
    });
    // Divider
    s.addShape(pres.shapes.RECTANGLE, {
      x: cx + 0.4, y: cardY + 1.05, w: cardW - 0.8, h: 0.012,
      fill: { color: C.border }, line: { type: "none" },
    });
    // Bullets
    s.addText(
      col.bullets.map((b, idx) => ({
        text: b,
        options: { bullet: { code: "25CF" }, breakLine: idx < col.bullets.length - 1 },
      })),
      {
        x: cx + 0.4, y: cardY + 1.25, w: cardW - 0.7, h: cardH - 1.45,
        fontFace: FONT_BODY, fontSize: 13.5, color: C.ink2,
        valign: "top", margin: 0, paraSpaceAfter: 6,
      }
    );
  });

  footer(s, 2);
}

// =====================================================================
// SLIDE 3 — Architecture
// =====================================================================
{
  const s = pres.addSlide();
  fillBg(s);

  // Eyebrow + title
  s.addText("ARCHITECTURE", {
    x: 0.6, y: 0.18, w: 6, h: 0.3,
    fontFace: FONT_BODY, fontSize: 10, color: C.violet, bold: true,
    margin: 0, charSpacing: 3,
  });
  s.addText("Stateless Spring Boot service in front of Gemini.", {
    x: 0.6, y: 0.5, w: 12, h: 0.6,
    fontFace: FONT_HEAD, fontSize: 26, color: C.ink, bold: true,
    valign: "middle", margin: 0, charSpacing: -0.5,
  });

  // Three big stacks: Browser | Spring Boot | Gemini
  const colW = 3.95, colH = 4.1, colY = 1.5;
  const colX = [0.6, 0.6 + colW + 0.3, 0.6 + (colW + 0.3) * 2];

  const stacks = [
    {
      title: "BROWSER",
      sub: "SPA · localhost:8081",
      accent: C.cyan,
      items: [
        "Hash-based router (5 pages)",
        "Ace editor + drag-drop",
        "JSZip — extract & patch zips",
        "Fix modal · live diff · accordion",
      ],
    },
    {
      title: "SPRING BOOT",
      sub: "Java 17 · WebFlux + JGit",
      accent: C.violet,
      items: [
        "ProjectIngestService (folder/git/zip)",
        "CodeReviewService · PromptBuilder",
        "CodeFixService (parallel, retry)",
        "Apply: disk · git push · INLINE",
      ],
    },
    {
      title: "GOOGLE GEMINI",
      sub: "Structured JSON · 16k out tokens",
      accent: C.pink,
      items: [
        "Primary: gemini-2.5-flash",
        "Fallback: 2.0-flash · 2.0-flash-lite",
        "...then gemini-flash-latest",
        "Retry-with-backoff on 503/504",
      ],
    },
  ];

  stacks.forEach((stk, i) => {
    const cx = colX[i];
    card(s, cx, colY, colW, colH, stk.accent);
    s.addText(stk.title, {
      x: cx + 0.4, y: colY + 0.25, w: colW - 0.8, h: 0.4,
      fontFace: FONT_HEAD, fontSize: 16, color: stk.accent, bold: true,
      valign: "middle", margin: 0, charSpacing: 2.5,
    });
    s.addText(stk.sub, {
      x: cx + 0.4, y: colY + 0.68, w: colW - 0.8, h: 0.3,
      fontFace: FONT_MONO, fontSize: 11, color: C.ink3,
      valign: "middle", margin: 0,
    });
    s.addShape(pres.shapes.RECTANGLE, {
      x: cx + 0.4, y: colY + 1.05, w: colW - 0.8, h: 0.012,
      fill: { color: C.border }, line: { type: "none" },
    });
    s.addText(
      stk.items.map((it, idx) => ({
        text: it,
        options: { bullet: { code: "25B8" }, breakLine: idx < stk.items.length - 1 },
      })),
      {
        x: cx + 0.4, y: colY + 1.2, w: colW - 0.7, h: colH - 1.4,
        fontFace: FONT_BODY, fontSize: 13, color: C.ink2,
        valign: "top", margin: 0, paraSpaceAfter: 6,
      }
    );
  });

  // Arrows between stacks (horizontal)
  const arrowY = colY + colH / 2 - 0.08;
  for (const ax of [colX[0] + colW + 0.04, colX[1] + colW + 0.04]) {
    s.addShape(pres.shapes.RIGHT_TRIANGLE, {
      x: ax - 0.02, y: arrowY - 0.05, w: 0.22, h: 0.26,
      fill: { color: C.violet }, line: { type: "none" }, rotate: 90,
    });
  }

  // Flow strip at bottom: Ingest → Review → Fix → Apply
  const flowY = colY + colH + 0.45;
  const fSteps = [
    { l: "INGEST",  c: C.cyan },
    { l: "REVIEW",  c: C.violet },
    { l: "FIX",     c: C.pink },
    { l: "APPLY",   c: C.amber },
  ];
  s.addText("REQUEST FLOW", {
    x: 0.6, y: flowY - 0.32, w: 6, h: 0.28,
    fontFace: FONT_BODY, fontSize: 10, color: C.violet, bold: true,
    margin: 0, charSpacing: 3,
  });
  const fW = 2.55, fH = 0.6, fGap = 0.18;
  let fx = 0.6;
  fSteps.forEach((st, idx) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
      x: fx, y: flowY, w: fW, h: fH,
      fill: { color: C.card2 }, line: { color: st.c, width: 1.25 },
      rectRadius: fH / 2,
    });
    s.addShape(pres.shapes.OVAL, {
      x: fx + 0.18, y: flowY + 0.18, w: 0.24, h: 0.24,
      fill: { color: st.c }, line: { type: "none" },
    });
    s.addText(String(idx + 1), {
      x: fx + 0.18, y: flowY + 0.18, w: 0.24, h: 0.24,
      fontFace: FONT_HEAD, fontSize: 11, color: C.bg, bold: true,
      valign: "middle", align: "center", margin: 0,
    });
    s.addText(st.l, {
      x: fx + 0.55, y: flowY, w: fW - 0.7, h: fH,
      fontFace: FONT_HEAD, fontSize: 14, color: st.c, bold: true,
      valign: "middle", margin: 0, charSpacing: 2.5,
    });
    fx += fW + fGap;
    if (idx < fSteps.length - 1) {
      s.addShape(pres.shapes.RIGHT_TRIANGLE, {
        x: fx - fGap + 0.02, y: flowY + fH / 2 - 0.08, w: 0.14, h: 0.16,
        fill: { color: C.borderHi }, line: { type: "none" }, rotate: 90,
      });
    }
  });

  footer(s, 3);
}

// =====================================================================
// SLIDE 4 — The Agent Loop
// =====================================================================
{
  const s = pres.addSlide();
  fillBg(s);

  s.addText("THE AGENT LOOP", {
    x: 0.6, y: 0.18, w: 6, h: 0.3,
    fontFace: FONT_BODY, fontSize: 10, color: C.pink, bold: true,
    margin: 0, charSpacing: 3,
  });
  s.addText("Not just a reviewer — it ships the fix.", {
    x: 0.6, y: 0.5, w: 12, h: 0.6,
    fontFace: FONT_HEAD, fontSize: 26, color: C.ink, bold: true,
    valign: "middle", margin: 0, charSpacing: -0.5,
  });

  // 4-step loop horizontally — bigger numbered tiles
  const steps = [
    { n: "01", t: "REVIEW",   d: "Per-file findings · severity tiers · architecture", c: C.cyan },
    { n: "02", t: "IDENTIFY", d: "Filter to CRITICAL + HIGH (the worst-first set)",   c: C.violet },
    { n: "03", t: "FIX",      d: "Patch in parallel · minimal edits · keep API stable", c: C.pink },
    { n: "04", t: "APPLY",    d: "Ship to disk · push to git · download a patched zip", c: C.amber },
  ];

  const stepY = 1.35, stepH = 2.05, stepW = 2.95, stepGap = 0.18;
  let sx = 0.6;
  steps.forEach((st, i) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
      x: sx, y: stepY, w: stepW, h: stepH,
      fill: { color: C.card },
      line: { color: C.border, width: 0.75 },
      rectRadius: 0.18, shadow: sh(),
    });
    s.addShape(pres.shapes.RECTANGLE, {
      x: sx + 0.18, y: stepY, w: stepW - 0.36, h: 0.05,
      fill: { color: st.c }, line: { type: "none" },
    });
    s.addText(st.n, {
      x: sx + 0.35, y: stepY + 0.18, w: 1.4, h: 0.85,
      fontFace: FONT_HEAD, fontSize: 44, color: st.c, bold: true,
      valign: "middle", margin: 0, charSpacing: -2,
    });
    s.addText(st.t, {
      x: sx + 0.35, y: stepY + 1.0, w: stepW - 0.7, h: 0.35,
      fontFace: FONT_HEAD, fontSize: 15, color: C.ink, bold: true,
      valign: "middle", margin: 0, charSpacing: 2,
    });
    s.addText(st.d, {
      x: sx + 0.35, y: stepY + 1.35, w: stepW - 0.7, h: 0.6,
      fontFace: FONT_BODY, fontSize: 11.5, color: C.ink2,
      valign: "top", margin: 0,
    });
    sx += stepW + stepGap;
    if (i < steps.length - 1) {
      s.addShape(pres.shapes.RIGHT_TRIANGLE, {
        x: sx - stepGap + 0.02, y: stepY + stepH / 2 - 0.1, w: 0.14, h: 0.2,
        fill: { color: C.borderHi }, line: { type: "none" }, rotate: 90,
      });
    }
  });

  // Three apply destinations
  s.addText("THE THREE APPLY DESTINATIONS", {
    x: 0.6, y: stepY + stepH + 0.35, w: 8, h: 0.3,
    fontFace: FONT_BODY, fontSize: 10, color: C.amber, bold: true,
    margin: 0, charSpacing: 3,
  });

  const dests = [
    {
      glyph: "F", iconColor: C.cyan,
      title: "Local folder · PATH",
      detail: "Overwrites originals in place · backs up to .buggycode-backup/<timestamp>/ · atomic temp-and-rename writes",
    },
    {
      glyph: "G", iconColor: C.violet,
      title: "Git remote · GIT",
      detail: "Re-clones with PAT · new branch off base · commits · pushes · returns the Compare/PR URL",
    },
    {
      glyph: "Z", iconColor: C.pink,
      title: "Zip upload · ZIP",
      detail: "Browser-side via JSZip · rebuilds archive with patched files · downloads <name>-buggycode-fix-<ts>.zip",
    },
  ];

  const dY = stepY + stepH + 0.7;
  const dW = (W - 0.6 * 2 - 0.3 * 2) / 3, dH = 1.55, dGap = 0.3;
  let dx = 0.6;
  dests.forEach((d) => {
    card(s, dx, dY, dW, dH);
    // Square "icon" badge with single bold initial
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
      x: dx + 0.35, y: dY + 0.3, w: 0.7, h: 0.7,
      fill: { color: d.iconColor },
      line: { type: "none" }, rectRadius: 0.14,
    });
    s.addText(d.glyph, {
      x: dx + 0.35, y: dY + 0.3, w: 0.7, h: 0.7,
      fontFace: FONT_HEAD, fontSize: 28, color: C.bg, bold: true,
      valign: "middle", align: "center", margin: 0,
    });
    s.addText(d.title, {
      x: dx + 1.2, y: dY + 0.28, w: dW - 1.4, h: 0.4,
      fontFace: FONT_HEAD, fontSize: 14, color: C.ink, bold: true,
      valign: "middle", margin: 0,
    });
    s.addText(d.detail, {
      x: dx + 1.2, y: dY + 0.7, w: dW - 1.4, h: 0.8,
      fontFace: FONT_BODY, fontSize: 11, color: C.ink2,
      valign: "top", margin: 0,
    });
    dx += dW + dGap;
  });

  footer(s, 4);
}

// =====================================================================
// SLIDE 5 — Engineering highlights
// =====================================================================
{
  const s = pres.addSlide();
  fillBg(s);

  s.addText("ENGINEERING HIGHLIGHTS", {
    x: 0.6, y: 0.18, w: 8, h: 0.3,
    fontFace: FONT_BODY, fontSize: 10, color: C.amber, bold: true,
    margin: 0, charSpacing: 3,
  });
  s.addText("Built like real software, not a demo script.", {
    x: 0.6, y: 0.5, w: 12, h: 0.6,
    fontFace: FONT_HEAD, fontSize: 26, color: C.ink, bold: true,
    valign: "middle", margin: 0, charSpacing: -0.5,
  });

  // 2x3 grid of highlight cards
  const tiles = [
    {
      h: "Model fallback chain",
      d: "Primary → 3 backups. On a 429 / RESOURCE_EXHAUSTED, the next model takes over automatically. The user never sees a dead end.",
      c: C.violet,
    },
    {
      h: "Retry with exponential backoff",
      d: "Transient 503 / 504 / I/O errors get 3 retries at 2s → 4s → 8s (max 12s). Quota errors skip retry and trigger fallback instead.",
      c: C.cyan,
    },
    {
      h: "Atomic disk writes + backups",
      d: "Temp file in same dir, then ATOMIC_MOVE. Originals saved to .buggycode-backup/<timestamp>/. CRLF preserved per file.",
      c: C.good,
    },
    {
      h: "Safety-first git push",
      d: "Always a NEW branch off base (never main). PAT held in memory only. Auto-detects GitHub/GitLab/Bitbucket for compare URLs.",
      c: C.pink,
    },
    {
      h: "Defensive ingest",
      d: "Zip-Slip path checks, lenient path resolver in fix, single-root folder collapsing. 200+ files in 4s on average.",
      c: C.amber,
    },
    {
      h: "Friendly error UI",
      d: "Classifies 'receive-pack not permitted', '401', 'branch exists', etc. — surfaces a one-click 'fix this' link instead of raw JSON.",
      c: C.bad,
    },
  ];

  const gridY = 1.4, rows = 2, cols = 3;
  const gW = (W - 0.6 * 2 - 0.3 * 2) / cols;
  const gH = 2.05, vGap = 0.25;
  tiles.forEach((t, idx) => {
    const r = Math.floor(idx / cols), c = idx % cols;
    const tx = 0.6 + c * (gW + 0.3);
    const ty = gridY + r * (gH + vGap);
    card(s, tx, ty, gW, gH, t.c);
    // Small accent dot
    s.addShape(pres.shapes.OVAL, {
      x: tx + 0.35, y: ty + 0.35, w: 0.22, h: 0.22,
      fill: { color: t.c }, line: { type: "none" },
    });
    s.addText(t.h, {
      x: tx + 0.7, y: ty + 0.27, w: gW - 0.9, h: 0.4,
      fontFace: FONT_HEAD, fontSize: 14, color: C.ink, bold: true,
      valign: "middle", margin: 0,
    });
    s.addText(t.d, {
      x: tx + 0.35, y: ty + 0.78, w: gW - 0.6, h: gH - 0.95,
      fontFace: FONT_BODY, fontSize: 11.5, color: C.ink2,
      valign: "top", margin: 0,
    });
  });

  // Stats strip at the bottom
  const strip = [
    { n: "30+", l: "Java files" },
    { n: "5",   l: "Routes" },
    { n: "3",   l: "Apply paths" },
    { n: "4",   l: "Gemini models" },
    { n: "60k", l: "Char prompt budget" },
  ];
  const stripY = 6.35, stripH = 0.7;
  const stripW = (W - 0.6 * 2 - 0.18 * 4) / strip.length;
  let stx = 0.6;
  strip.forEach((m) => {
    s.addShape(pres.shapes.ROUNDED_RECTANGLE, {
      x: stx, y: stripY, w: stripW, h: stripH,
      fill: { color: C.card2 },
      line: { color: C.border, width: 0.5 },
      rectRadius: 0.1,
    });
    s.addText(m.n, {
      x: stx, y: stripY + 0.05, w: stripW * 0.55, h: stripH - 0.1,
      fontFace: FONT_HEAD, fontSize: 22, color: C.violet, bold: true,
      valign: "middle", align: "right", margin: 0, charSpacing: -1,
    });
    s.addText(m.l.toUpperCase(), {
      x: stx + stripW * 0.55 + 0.05, y: stripY, w: stripW * 0.45 - 0.08, h: stripH,
      fontFace: FONT_BODY, fontSize: 9.5, color: C.ink3, bold: true,
      valign: "middle", margin: 0, charSpacing: 2,
    });
    stx += stripW + 0.18;
  });

  footer(s, 5);
}

// -------------------- Render --------------------
pres.writeFile({ fileName: "BuggyCode-Pitch.pptx" }).then((p) => {
  console.log("Wrote:", p);
});
