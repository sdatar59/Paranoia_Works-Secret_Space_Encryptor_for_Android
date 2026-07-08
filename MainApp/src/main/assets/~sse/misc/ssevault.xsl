<?xml version="1.0" encoding="UTF-8"?>
<!--
  ssevault.xsl - human-readable browser view for S.S.E. Password Vault XML exports
  (Paranoia Works, 2026)

  USAGE
    1. Put this file in the SAME directory as the exported vault XML.
    2. Add this line to the XML, right after the <?xml version...?> declaration:
         <?xml-stylesheet type="text/xsl" href="ssevault.xsl"?>
    3. Open the XML in a web browser.

  BROWSER NOTES
    - Firefox renders it directly from disk (file://).
    - Chrome/Edge block XSLT for local files (file:// cross-origin rule); either use
      Firefox, or serve the directory over HTTP (e.g. "python -m http.server"), or
      start the browser with the "allow-file-access-from-files" flag.

  COVERS: VaultV2.asXML() format - Folder{Name,Comment,Position,IconCode,Items} with
  Item / ExtendedItem (Account, URL, CustomElements) / KemItem (Algorithm + key material).
  Passwords and key material are NOT rendered into visible text: they stay in data
  attributes, masked until clicked (JavaScript required for reveal/copy/search).
-->
<xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform">
<xsl:output method="html" encoding="UTF-8"/>

<!-- ============================================================ root -->
<xsl:template match="/Vault">
<html>
<head>
<title>Password Vault</title>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<style>
:root {
  --bg: #f2f3f7; --card: #ffffff; --ink: #1c1e26; --muted: #6b7080;
  --line: #e3e5ec; --accent: #3d6df2; --head: #fbfbfd;
  --chip: #eef0f6; --ok: #0c8a43; --warn-bg: #fff7e0; --warn-ink: #7a5b00;
}
@media (prefers-color-scheme: dark) {
  :root {
    --bg: #14161c; --card: #1e2129; --ink: #e8eaf0; --muted: #9aa0af;
    --line: #2c303b; --accent: #7c9cff; --head: #232733;
    --chip: #2a2e39; --ok: #4cc57e; --warn-bg: #3a3320; --warn-ink: #e8cf7a;
  }
}
* { box-sizing: border-box; }
body {
  margin: 0; background: var(--bg); color: var(--ink);
  font: 15px/1.45 -apple-system, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
}
.wrap { max-width: 880px; margin: 0 auto; padding: 20px 16px 60px; }

/* header */
.top { display: flex; flex-wrap: wrap; align-items: baseline; gap: 8px 14px; margin-bottom: 6px; }
.top h1 { font-size: 24px; margin: 0; letter-spacing: .2px; }
.top .sub { color: var(--muted); font-size: 13px; }
.controls { display: flex; flex-wrap: wrap; gap: 8px; margin: 14px 0 22px; align-items: center; }
#q {
  flex: 1 1 240px; padding: 9px 12px; font-size: 15px; color: var(--ink);
  background: var(--card); border: 1px solid var(--line); border-radius: 8px; outline: none;
}
#q:focus { border-color: var(--accent); }
.controls button {
  padding: 8px 12px; font-size: 13px; color: var(--ink); background: var(--card);
  border: 1px solid var(--line); border-radius: 8px; cursor: pointer; white-space: nowrap;
}
.controls button:hover { border-color: var(--accent); }
#stats { color: var(--muted); font-size: 13px; margin: -12px 0 16px 2px; }

/* folders */
.folder { background: var(--card); border: 1px solid var(--line); border-radius: 12px; margin-bottom: 14px; overflow: hidden; }
.fhead { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; padding: 12px 14px; cursor: pointer; background: var(--head); user-select: none; }
.fhead h2 { font-size: 16px; margin: 0; flex: none; max-width: 100%; overflow-wrap: anywhere; }
.fhead .fcomment { color: var(--muted); font-size: 13px; margin: 0; flex: 1 1 120px; overflow-wrap: anywhere; }
.fhead .count { color: var(--muted); font-size: 12px; white-space: nowrap; margin-left: auto; }
.fhead .chev { color: var(--muted); font-size: 11px; transition: transform .15s; }
.folder.closed .chev { transform: rotate(-90deg); }
.folder.closed .fbody { display: none; }
.fbody { padding: 6px 14px 12px; }

/* folder icon: CSS folder shape (colored) or emoji for special icon codes */
.ficon { position: relative; width: 26px; height: 19px; border-radius: 3px 4px 4px 4px; flex: none; background: #e8c400; margin-top: 2px; }
.ficon::before { content: ""; position: absolute; top: -5px; left: 0; width: 12px; height: 5px; border-radius: 3px 3px 0 0; background: inherit; }
.ficon.emoji { background: none !important; width: auto; height: auto; font-size: 20px; line-height: 1; margin-top: 0; }
.ficon.emoji::before { display: none; }

/* items */
.item { border-top: 1px solid var(--line); padding: 12px 2px 12px; }
.item:first-child { border-top: none; }
.ihead { display: flex; align-items: baseline; gap: 10px; flex-wrap: wrap; }
.idot { width: 13px; height: 13px; border-radius: 50%; flex: none; align-self: center; background: #e8c400; color: #fff; font-size: 10px; font-weight: 700; line-height: 13px; text-align: center; }
.idot.emoji { background: none !important; width: auto; height: auto; font-size: 14px; line-height: 1; color: inherit; }
.ihead h3 { font-size: 15px; margin: 0; overflow-wrap: anywhere; }
.badge { font-size: 10px; font-weight: 600; letter-spacing: .5px; color: var(--accent); border: 1px solid var(--accent); border-radius: 4px; padding: 1px 6px; }
.modified { margin-left: auto; color: var(--muted); font-size: 12px; white-space: nowrap; }

.fields { margin-top: 8px; display: grid; grid-template-columns: minmax(84px, max-content) 1fr; gap: 5px 14px; }
.lbl { color: var(--muted); font-size: 13px; padding-top: 1px; white-space: nowrap; }
.valwrap { display: flex; align-items: flex-start; gap: 8px; min-width: 0; }
.val { overflow-wrap: anywhere; min-width: 0; }
.val a { color: var(--accent); text-decoration: none; }
.val a:hover { text-decoration: underline; }
.val.mono, .secret.on { font-family: ui-monospace, Consolas, Menlo, monospace; font-size: 13px; }
.secret { color: var(--muted); letter-spacing: 2px; cursor: pointer; }
.secret.on { color: var(--ink); letter-spacing: 0; }
.comment { grid-column: 1 / -1; color: var(--ink); background: var(--chip); border-radius: 8px; padding: 8px 10px; font-size: 13.5px; white-space: pre-wrap; overflow-wrap: anywhere; }

/* small action buttons */
.act { flex: none; border: 1px solid var(--line); background: var(--card); color: var(--muted); border-radius: 6px; font-size: 12px; line-height: 1; padding: 3px 7px; cursor: pointer; }
.act:hover { color: var(--ink); border-color: var(--accent); }
.act.done { color: var(--ok); border-color: var(--ok); }

.hidden { display: none !important; }
#noresults { color: var(--muted); text-align: center; padding: 30px 0; display: none; }

.warnbox { background: var(--warn-bg); color: var(--warn-ink); border-radius: 10px; padding: 10px 14px; font-size: 13px; margin: 26px 0 0; }
noscript div { background: var(--warn-bg); color: var(--warn-ink); border-radius: 10px; padding: 10px 14px; font-size: 13px; margin: 0 0 16px; }

@media print {
  .controls, .act { display: none !important; }
  .folder.closed .fbody { display: block; }
  body { background: #fff; }
  .folder { break-inside: avoid; }
}
</style>
</head>
<body>
<div class="wrap">

  <div class="top">
    <h1>Password Vault</h1>
    <span class="sub" id="fileinfo">
      <xsl:value-of select="count(Folder)"/>
      <xsl:text> folders / </xsl:text>
      <xsl:value-of select="count(Folder/Items/*)"/>
      <xsl:text> items</xsl:text>
    </span>
  </div>

  <noscript><div>JavaScript is disabled: search, password reveal and copy are unavailable (passwords stay masked).</div></noscript>

  <div class="controls">
    <input id="q" type="search" placeholder="Search names, accounts, URLs, comments..." oninput="doSearch()"/>
    <button onclick="setAllFolders(false)">Expand all</button>
    <button onclick="setAllFolders(true)">Collapse all</button>
    <button id="revealbtn" onclick="toggleRevealAll()">Show passwords</button>
  </div>
  <div id="stats"></div>

  <xsl:for-each select="Folder">
    <xsl:sort select="Position" data-type="number"/>
    <section class="folder">
      <div class="fhead" onclick="toggleFolder(this)">
        <span class="ficon" data-clr="{IconCode}"></span>
        <h2 class="s"><xsl:call-template name="orUntitled"><xsl:with-param name="v" select="Name"/></xsl:call-template></h2>
        <xsl:if test="normalize-space(Comment) != ''">
          <p class="fcomment s"><xsl:value-of select="Comment"/></p>
        </xsl:if>
        <span class="count" data-n="{count(Items/*)}">
          <xsl:value-of select="count(Items/*)"/>
          <xsl:choose>
            <xsl:when test="count(Items/*) = 1"> item</xsl:when>
            <xsl:otherwise> items</xsl:otherwise>
          </xsl:choose>
        </span>
        <span class="chev">&#9660;</span>
      </div>
      <div class="fbody">
        <xsl:apply-templates select="Items/*"/>
        <div class="noitems-msg hidden" style="color:var(--muted);font-size:13px;padding:8px 2px;">No matching items in this folder.</div>
      </div>
    </section>
  </xsl:for-each>

  <div id="noresults">Nothing found.</div>

  <div class="warnbox">
    <b>Security note:</b> this document contains your passwords (masked, but present in the file
    in plain text). Keep the XML file in a safe place and delete it securely when no longer needed.
    Close this tab when done.
  </div>
</div>

<script>
<![CDATA[
/* ---- icon colors: IconCode is an Android ARGB int; specials map to emoji ---- */
var SPECIAL = {
  '0078f0':'🌐','0079f0':'👤','007af0':'✉️','007bf0':'📶',
  '007cf0':'👥','007df0':'☁️','646464':'💾','646465':'🗄️',
  '646466':'🔧','646467':'📝','646468':'🗑️','646469':'📄',
  '64646a':'📁','64646b':'💻','64646c':'📱','c8a014':'💰',
  'c8a015':'💳','c8a016':'₿','0aff87':'🌴','0aff88':'🎮',
  'f06400':'💼','f06401':'🎓','ffff01':'💡','006e50':'🐘',
  'ffff02':'📌','fefefe':'🔑'
};
function clrHex(code) {
  var n = parseInt(code, 10);
  if (isNaN(n) || n === -1) return 'ffff00';           /* app fallback = yellow */
  n = n >>> 0;
  var h = (n & 16777215).toString(16);
  while (h.length !== 6) h = '0' + h;
  return h;
}
function paintIcons() {
  var icons = document.querySelectorAll('.ficon'), i, hex, el;
  for (i = 0; icons.length > i; ++i) {
    el = icons[i]; hex = clrHex(el.getAttribute('data-clr'));
    if (SPECIAL[hex]) { el.className = 'ficon emoji'; el.textContent = SPECIAL[hex]; }
    else if (hex === 'ff0101') { el.style.background = '#e02020'; }  /* Important */
    else el.style.background = '#' + hex;
  }
  var dots = document.querySelectorAll('.idot');
  for (i = 0; dots.length > i; ++i) {
    el = dots[i]; hex = clrHex(el.getAttribute('data-clr'));
    if (hex === 'ff0101') { el.style.background = '#e02020'; el.textContent = '!'; }
    else if (SPECIAL[hex]) { el.className = 'idot emoji'; el.textContent = SPECIAL[hex]; }
    else el.style.background = '#' + hex;
  }
}

/* ---- folders ---- */
function toggleFolder(head) { head.parentNode.classList.toggle('closed'); }
function setAllFolders(closed) {
  var f = document.querySelectorAll('.folder'), i;
  for (i = 0; f.length > i; ++i) f[i].classList[closed ? 'add' : 'remove']('closed');
}

/* ---- secrets: value lives only in data-v until revealed ---- */
var MASK = '••••••••';
function setSecret(el, on) {
  if (on) { el.textContent = el.getAttribute('data-v'); el.classList.add('on'); }
  else { el.textContent = MASK; el.classList.remove('on'); }
}
function toggleSecret(el) { setSecret(el, !el.classList.contains('on')); syncRevealBtn(); }
var allShown = false;
function toggleRevealAll() {
  allShown = !allShown;
  var s = document.querySelectorAll('.secret'), i;
  for (i = 0; s.length > i; ++i) setSecret(s[i], allShown);
  syncRevealBtn();
}
function syncRevealBtn() {
  var s = document.querySelectorAll('.secret'), i, shown = 0;
  for (i = 0; s.length > i; ++i) if (s[i].classList.contains('on')) ++shown;
  allShown = (shown === s.length && s.length > 0);
  document.getElementById('revealbtn').textContent = allShown ? 'Hide passwords' : 'Show passwords';
}

/* ---- copy ---- */
function flash(btn) {
  var t = btn.textContent; btn.textContent = '✓'; btn.classList.add('done');
  setTimeout(function () { btn.textContent = t; btn.classList.remove('done'); }, 1100);
}
function copyText(btn, txt) {
  function fallback() {
    var ta = document.createElement('textarea');
    ta.value = txt; ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select();
    try { document.execCommand('copy'); flash(btn); } catch (e) {}
    document.body.removeChild(ta);
  }
  if (navigator.clipboard && navigator.clipboard.writeText) {
    navigator.clipboard.writeText(txt).then(function () { flash(btn); }, fallback);
  } else fallback();
}
function copyVal(btn) { copyText(btn, btn.parentNode.querySelector('.val').textContent); }
function copySecret(btn) { copyText(btn, btn.parentNode.querySelector('.secret').getAttribute('data-v')); }

/* ---- search: index = folder name + item's searchable (.s) texts; AND of tokens ---- */
var itemIndex = [];
function buildIndex() {
  var folders = document.querySelectorAll('.folder'), i, j;
  for (i = 0; folders.length > i; ++i) {
    var fname = folders[i].querySelector('.fhead h2').textContent.toLowerCase();
    var items = folders[i].querySelectorAll('.item');
    for (j = 0; items.length > j; ++j) {
      var parts = [fname], ss = items[j].querySelectorAll('.s'), k;
      for (k = 0; ss.length > k; ++k) parts.push(ss[k].textContent.toLowerCase());
      itemIndex.push({ el: items[j], folder: folders[i], text: parts.join('\n') });
    }
  }
}
function doSearch() {
  var q = document.getElementById('q').value.toLowerCase();
  var tokens = q.split(/\s+/).filter(function (t) { return t.length > 0; });
  var i, j, visTotal = 0;
  for (i = 0; itemIndex.length > i; ++i) {
    var e = itemIndex[i], match = true;
    for (j = 0; tokens.length > j; ++j) {
      if (e.text.indexOf(tokens[j]) === -1) { match = false; break; }
    }
    e.el.classList[match ? 'remove' : 'add']('hidden');
    if (match) ++visTotal;
  }
  var folders = document.querySelectorAll('.folder');
  for (i = 0; folders.length > i; ++i) {
    var items = folders[i].querySelectorAll('.item'), vis = 0;
    for (j = 0; items.length > j; ++j) if (!items[j].classList.contains('hidden')) ++vis;
    var filtering = tokens.length > 0;
    folders[i].classList[(filtering && vis === 0) ? 'add' : 'remove']('hidden');
    if (filtering && vis > 0) folders[i].classList.remove('closed');
    var cnt = folders[i].querySelector('.count'), n = cnt.getAttribute('data-n');
    var word = (n === '1') ? ' item' : ' items';
    cnt.textContent = filtering ? (vis + ' / ' + n + word) : (n + word);
    var msg = folders[i].querySelector('.noitems-msg');
    if (msg) msg.classList.add('hidden');
  }
  document.getElementById('noresults').style.display =
      (tokens.length > 0 && visTotal === 0) ? 'block' : 'none';
  document.getElementById('stats').textContent =
      tokens.length > 0 ? (visTotal + ' matching item' + (visTotal === 1 ? '' : 's')) : '';
}

/* ---- init ---- */
(function () {
  paintIcons();
  buildIndex();
  var m = location.pathname.match(/([^\/\\]+)$/);
  if (m && m[1] !== 'srcdoc') {   /* skip the meaningless name a sandboxed viewer frame reports */
    var info = document.getElementById('fileinfo');
    info.textContent = decodeURIComponent(m[1]) + ' — ' + info.textContent;
  }
})();
]]>
</script>
</body>
</html>
</xsl:template>

<!-- ============================================================ items -->
<xsl:template match="Item | ExtendedItem | KemItem">
  <article class="item">
    <div class="ihead">
      <span class="idot" data-clr="{IconCode}"></span>
      <h3 class="s"><xsl:call-template name="orUntitled"><xsl:with-param name="v" select="Name"/></xsl:call-template></h3>
      <xsl:if test="self::KemItem"><span class="badge">KEY PAIR</span></xsl:if>
      <span class="modified"><xsl:value-of select="translate(Modified, 'T', ' ')"/></span>
    </div>
    <div class="fields">
      <xsl:if test="Account">
        <xsl:call-template name="textRow">
          <xsl:with-param name="label">Account</xsl:with-param>
          <xsl:with-param name="value" select="Account"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="Password">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Password</xsl:with-param>
          <xsl:with-param name="value" select="Password"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="normalize-space(URL) != ''">
        <span class="lbl">URL</span>
        <span class="valwrap">
          <span class="val s"><a href="{URL}" target="_blank" rel="noopener noreferrer"><xsl:value-of select="URL"/></a></span>
          <button class="act" onclick="copyVal(this)" title="Copy">Copy</button>
        </span>
      </xsl:if>
      <xsl:if test="Algorithm">
        <xsl:call-template name="textRow">
          <xsl:with-param name="label">Algorithm</xsl:with-param>
          <xsl:with-param name="value" select="Algorithm"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="PrivateKey">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Private Key</xsl:with-param>
          <xsl:with-param name="value" select="PrivateKey"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="PublicKey">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Public Key</xsl:with-param>
          <xsl:with-param name="value" select="PublicKey"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="Secret">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Shared Secret</xsl:with-param>
          <xsl:with-param name="value" select="Secret"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="SecretEncapsulated">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Secret (encaps.)</xsl:with-param>
          <xsl:with-param name="value" select="SecretEncapsulated"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:if test="SecretExtracted">
        <xsl:call-template name="secretRow">
          <xsl:with-param name="label">Secret (extract.)</xsl:with-param>
          <xsl:with-param name="value" select="SecretExtracted"/>
        </xsl:call-template>
      </xsl:if>
      <xsl:for-each select="CustomElements/Element">
        <span class="lbl s"><xsl:value-of select="Name"/></span>
        <span class="valwrap">
          <span class="val s"><xsl:value-of select="Value"/></span>
          <button class="act" onclick="copyVal(this)" title="Copy">Copy</button>
        </span>
      </xsl:for-each>
      <xsl:if test="normalize-space(Comment) != ''">
        <div class="comment s"><xsl:value-of select="Comment"/></div>
      </xsl:if>
    </div>
  </article>
</xsl:template>

<!-- plain copyable row -->
<xsl:template name="textRow">
  <xsl:param name="label"/>
  <xsl:param name="value"/>
  <xsl:if test="normalize-space($value) != ''">
    <span class="lbl"><xsl:value-of select="$label"/></span>
    <span class="valwrap">
      <span class="val s"><xsl:value-of select="$value"/></span>
      <button class="act" onclick="copyVal(this)" title="Copy">Copy</button>
    </span>
  </xsl:if>
</xsl:template>

<!-- masked row: value only in data-v, revealed on click -->
<xsl:template name="secretRow">
  <xsl:param name="label"/>
  <xsl:param name="value"/>
  <span class="lbl"><xsl:value-of select="$label"/></span>
  <span class="valwrap">
    <span class="val secret" onclick="toggleSecret(this)" title="Click to show/hide">
      <xsl:attribute name="data-v"><xsl:value-of select="$value"/></xsl:attribute>
      <xsl:text>&#8226;&#8226;&#8226;&#8226;&#8226;&#8226;&#8226;&#8226;</xsl:text>
    </span>
    <button class="act" onclick="copySecret(this)" title="Copy">Copy</button>
  </span>
</xsl:template>

<xsl:template name="orUntitled">
  <xsl:param name="v"/>
  <xsl:choose>
    <xsl:when test="normalize-space($v) != ''"><xsl:value-of select="$v"/></xsl:when>
    <xsl:otherwise>(untitled)</xsl:otherwise>
  </xsl:choose>
</xsl:template>

</xsl:stylesheet>
