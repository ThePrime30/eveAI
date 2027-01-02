/* NymAsk web app. Same protocol as the Android app: POST /v1/chat with X-Device-Id, streamed SSE back.
   Chats live only in this browser (IndexedDB). No analytics, no trackers, no accounts. */
(function () {
  "use strict";
  var API = "https://eveai.eveai-app.workers.dev";
  var MAX_HISTORY = 12;
  var MAX_SIDE = 1280, THUMB_SIDE = 384, MAX_JPEG_BYTES = 1000000;
  var DEFAULT_PHOTO_PROMPT = "Explain this image and solve any problems in it.";
  var FALLBACK_MODELS = [
    { id: "auto", label: "Auto", note: "Best free model available right now" },
    { id: "gemma-4-31b", label: "Gemma 4 31B", note: "Google, open weights" },
    { id: "gemma-4-26b", label: "Gemma 4 26B A4B", note: "Google, open weights, fast" },
    { id: "gpt-oss-120b", label: "gpt-oss 120B", note: "OpenAI, open weights, very fast" },
    { id: "gpt-oss-20b", label: "gpt-oss 20B", note: "OpenAI, open weights, light" }
  ];
  var ERRORS = {
    rate_limited: "Too many messages at once. Wait a minute and try again.",
    busy: "The free models are busy right now. Try again in a minute.",
    upstream_unavailable: "No model is available right now. Try again shortly.",
    too_large: "This chat is too long. Start a new chat.",
    image_too_large: "This photo is too large. Choose a smaller photo.",
    image_rate_limited: "Too many photos at once. Wait a minute and try again.",
    bad_image: "This photo could not be read. Try another photo.",
    network: "Can’t reach NymAsk. Check your connection and try again.",
    photo_unreadable: "This photo could not be read. Try another photo."
  };
  var NOTICES = {
    search_unavailable: "Web search wasn’t available, so this answer is from the model alone.",
    search_rate_limited: "Web search is paused for a minute, so this answer is from the model alone."
  };

  var $ = function (id) { return document.getElementById(id); };
  var el = {
    app: $("app"), scroll: $("scroll"), msgs: $("msgs"), empty: $("empty"), input: $("input"), send: $("sendBtn"),
    web: $("webBtn"), file: $("fileIn"), preview: $("preview"), previewImg: $("previewImg"), removePhoto: $("removePhoto"),
    menu: $("menuBtn"), drawer: $("drawer"), scrim: $("scrim"), chatList: $("chatList"), newBtn: $("newBtn"), drawerNew: $("drawerNew"),
    modelBtn: $("modelBtn"), modelLabel: $("modelLabel"), modelSheet: $("modelSheet"), modelList: $("modelList"),
    privacySheet: $("privacySheet"), privacyBtn: $("privacyBtn"), privacyOk: $("privacyOk"), lang: $("langSel"),
    deleteAll: $("deleteAllBtn"), confirm: $("confirmSheet"), confirmText: $("confirmText"), confirmYes: $("confirmYes"), confirmNo: $("confirmNo"),
    toast: $("toast")
  };

  /* ---------- settings (localStorage) ---------- */
  function lsGet(k, d) { try { var v = localStorage.getItem("eve." + k); return v === null ? d : v; } catch (e) { return d; } }
  function lsSet(k, v) { try { localStorage.setItem("eve." + k, v); } catch (e) {} }
  function newDeviceId() {
    if (window.crypto && crypto.randomUUID) return crypto.randomUUID();
    var b = new Uint8Array(16); crypto.getRandomValues(b);
    b[6] = (b[6] & 15) | 64; b[8] = (b[8] & 63) | 128;
    var h = Array.prototype.map.call(b, function (x) { return (x + 256).toString(16).slice(1); }).join("");
    return h.slice(0, 8) + "-" + h.slice(8, 12) + "-" + h.slice(12, 16) + "-" + h.slice(16, 20) + "-" + h.slice(20);
  }
  var deviceId = lsGet("device", "");
  if (!/^[A-Za-z0-9-]{16,64}$/.test(deviceId)) { deviceId = newDeviceId(); lsSet("device", deviceId); }
  var settings = { web: lsGet("web", "1") === "1", model: lsGet("model", "auto"), lang: lsGet("lang", "en") };
  var models = FALLBACK_MODELS.slice();

  /* ---------- storage (IndexedDB, with an in-memory fallback) ---------- */
  var mem = {};
  var dbp = new Promise(function (res) {
    try {
      var r = indexedDB.open("eveai", 1);
      r.onupgradeneeded = function () { r.result.createObjectStore("chats", { keyPath: "id" }); };
      r.onsuccess = function () { res(r.result); };
      r.onerror = function () { res(null); };
    } catch (e) { res(null); }
  });
  function tx(mode, fn) {
    return dbp.then(function (db) {
      if (!db) return fn(null);
      return new Promise(function (res, rej) {
        var t = db.transaction("chats", mode), st = t.objectStore("chats"), out = fn(st);
        t.oncomplete = function () { res(out && out.result !== undefined ? out.result : out); };
        t.onerror = function () { rej(t.error); };
      });
    });
  }
  var store = {
    all: function () {
      return tx("readonly", function (st) { return st ? st.getAll() : Object.keys(mem).map(function (k) { return mem[k]; }); })
        .then(function (a) { return (a || []).sort(function (x, y) { return y.updated - x.updated; }); });
    },
    put: function (c) { mem[c.id] = c; return tx("readwrite", function (st) { return st && st.put(c); }).catch(function () {}); },
    del: function (id) { delete mem[id]; return tx("readwrite", function (st) { return st && st.delete(id); }).catch(function () {}); },
    clear: function () { mem = {}; return tx("readwrite", function (st) { return st && st.clear(); }).catch(function () {}); }
  };

  /* ---------- state ---------- */
  var chats = [];
  var chat = null;          // current chat {id,title,updated,messages:[{role,content,image?,sources?,notice?}]}
  var pending = null;       // {dataUrl, thumb}
  var busy = null;          // AbortController while streaming

  /* ---------- viewport: keep the app exactly the visible size (iOS keyboard), never scroll the page ---------- */
  var vv = window.visualViewport;
  function fitViewport() {
    if (!vv) return;
    el.app.style.height = vv.height + "px";
    el.app.style.transform = vv.offsetTop ? "translateY(" + vv.offsetTop + "px)" : "";
  }
  if (vv) { vv.addEventListener("resize", fitViewport); vv.addEventListener("scroll", fitViewport); fitViewport(); }
  window.addEventListener("scroll", function () { if (window.scrollY) window.scrollTo(0, 0); }, { passive: true });

  /* ---------- helpers ---------- */
  function uid() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 8); }
  function toast(msg) {
    el.toast.textContent = msg; el.toast.hidden = false;
    clearTimeout(toast.t); toast.t = setTimeout(function () { el.toast.hidden = true; }, 1600);
  }
  function host(u) { try { return new URL(u).hostname.replace(/^www\./, ""); } catch (e) { return u; } }
  function linkCitations(text, sources) {
    if (!sources || !sources.length) return text;
    var by = {}; sources.forEach(function (s) { by[s.n] = s; });
    return text.replace(/\[(\d{1,2}(?:\s*,\s*\d{1,2})*)\](?!\()/g, function (m, g) {
      var nums = g.split(",").map(function (x) { return parseInt(x.trim(), 10); });
      if (nums.some(function (n) { return !by[n]; })) return m;
      return nums.map(function (n) { return "[\\[" + n + "\\]](" + by[n].url.replace(/\)/g, "%29").replace(/ /g, "%20") + ")"; }).join("");
    });
  }
  function shareText(m) {
    var t = (m.content || "").trim();
    if (m.sources && m.sources.length) t += "\n\nSources:\n" + m.sources.map(function (s) { return "[" + s.n + "] " + s.title + " — " + s.url; }).join("\n");
    return t;
  }
  function copy(text) {
    var done = function () { toast("Copied"); };
    if (navigator.clipboard && window.isSecureContext) return navigator.clipboard.writeText(text).then(done, fallback);
    fallback();
    function fallback() {
      var ta = document.createElement("textarea"); ta.value = text; ta.setAttribute("readonly", "");
      ta.className = "offscreen"; ta.style.position = "fixed"; ta.style.opacity = "0"; document.body.appendChild(ta);
      ta.select(); try { document.execCommand("copy"); done(); } catch (e) {} document.body.removeChild(ta);
    }
  }
  function share(text) {
    if (navigator.share) navigator.share({ text: text }).catch(function () {});
    else copy(text);
  }
  var ICON = {
    copy: '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="8" y="8" width="12" height="12" rx="2.5"/><path d="M16 8V6a2 2 0 00-2-2H6a2 2 0 00-2 2v8a2 2 0 002 2h2"/></svg>',
    share: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 15V3M7.5 7.5L12 3l4.5 4.5"/><path d="M5 12v7a2 2 0 002 2h10a2 2 0 002-2v-7"/></svg>',
    retry: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 12a8 8 0 0113.7-5.7L20 8.5M20 4v4.5h-4.5M20 12a8 8 0 01-13.7 5.7L4 15.5M4 20v-4.5h4.5"/></svg>',
    del: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13"/></svg>'
  };

  /* ---------- rendering ---------- */
  var stick = true;
  el.scroll.addEventListener("scroll", function () {
    stick = el.scroll.scrollHeight - el.scroll.scrollTop - el.scroll.clientHeight < 80;
  }, { passive: true });
  function toBottom(force) { if (force || stick) el.scroll.scrollTop = el.scroll.scrollHeight; }

  function userNode(m) {
    var w = document.createElement("div"); w.className = "msg user";
    var b = document.createElement("div"); b.className = "bubble";
    if (m.image) { var img = document.createElement("img"); img.src = m.image; img.alt = "Photo"; b.appendChild(img); }
    if (m.content && !(m.image && m.content === DEFAULT_PHOTO_PROMPT && m.auto)) b.appendChild(document.createTextNode(m.content));
    w.appendChild(b); return w;
  }
  function botNode(m, isLast) {
    var w = document.createElement("div"); w.className = "msg bot";
    var b = document.createElement("div"); b.className = "bubble md";
    b.innerHTML = EveMD.render(linkCitations(m.content || "", m.sources));
    w.appendChild(b);
    if (m.sources && m.sources.length) w.appendChild(sourcesNode(m.sources));
    var a = document.createElement("div"); a.className = "acts";
    a.appendChild(actBtn(ICON.copy, "Copy", function () { copy(shareText(m)); }));
    a.appendChild(actBtn(ICON.share, "Share", function () { share(shareText(m)); }));
    if (isLast) a.appendChild(actBtn(ICON.retry, "Try again", retry));
    w.appendChild(a);
    if (m.notice && NOTICES[m.notice]) { var n = document.createElement("div"); n.className = "note"; n.textContent = NOTICES[m.notice]; w.appendChild(n); }
    return w;
  }
  function sourcesNode(sources) {
    var s = document.createElement("div"); s.className = "srcs";
    sources.forEach(function (src) {
      var a = document.createElement("a"); a.className = "src"; a.href = src.url; a.target = "_blank"; a.rel = "noopener noreferrer";
      var b = document.createElement("b"); b.textContent = "[" + src.n + "] " + host(src.url);
      var t = document.createElement("span"); t.textContent = src.title;
      a.appendChild(b); a.appendChild(t); s.appendChild(a);
    });
    return s;
  }
  function actBtn(icon, label, fn) {
    var b = document.createElement("button"); b.type = "button"; b.innerHTML = icon; b.setAttribute("aria-label", label);
    var sp = document.createElement("span"); sp.textContent = label; b.appendChild(sp);
    b.addEventListener("click", fn); return b;
  }
  function renderChat() {
    el.msgs.textContent = "";
    var ms = chat ? chat.messages : [];
    var lastBot = -1; ms.forEach(function (m, i) { if (m.role === "assistant") lastBot = i; });
    ms.forEach(function (m, i) { el.msgs.appendChild(m.role === "user" ? userNode(m) : botNode(m, i === lastBot && i === ms.length - 1)); });
    el.empty.hidden = ms.length > 0;
    stick = true; toBottom(true);
  }
  function showError(code, msg) {
    var d = document.createElement("div"); d.className = "err";
    var t = document.createElement("span"); t.textContent = ERRORS[code] || msg || ("Something went wrong (" + code + "). Try again.");
    d.appendChild(t);
    if (code !== "too_large") { var r = document.createElement("button"); r.type = "button"; r.textContent = "Try again"; r.addEventListener("click", retry); d.appendChild(r); }
    el.msgs.appendChild(d); toBottom(true);
  }
  function renderList() {
    el.chatList.textContent = "";
    if (!chats.length) { var n = document.createElement("li"); n.className = "none"; n.textContent = "No chats yet"; el.chatList.appendChild(n); return; }
    chats.forEach(function (c) {
      var li = document.createElement("li"); if (chat && c.id === chat.id) li.className = "on";
      var o = document.createElement("button"); o.type = "button"; o.className = "open"; o.textContent = c.title || "New chat";
      o.addEventListener("click", function () { if (busy) stop(); chat = c; renderChat(); closeDrawer(); });
      var d = document.createElement("button"); d.type = "button"; d.className = "del"; d.innerHTML = ICON.del; d.setAttribute("aria-label", "Delete chat");
      d.addEventListener("click", function () {
        confirmAsk("Delete this chat?", function () {
          if (chat && chat.id === c.id) { if (busy) stop(); chat = null; renderChat(); }
          store.del(c.id).then(loadList);
        });
      });
      li.appendChild(o); li.appendChild(d); el.chatList.appendChild(li);
    });
  }
  function loadList() { return store.all().then(function (a) { chats = a; renderList(); }); }

  /* ---------- composer ---------- */
  function autosize() {
    el.input.style.height = "auto";
    el.input.style.height = Math.min(el.input.scrollHeight, 140) + "px";
  }
  function updateSend() {
    if (busy) { el.send.disabled = false; el.send.classList.add("stop"); el.send.setAttribute("aria-label", "Stop"); return; }
    el.send.classList.remove("stop"); el.send.setAttribute("aria-label", "Send");
    el.send.disabled = !el.input.value.trim() && !pending;
  }
  el.input.addEventListener("input", function () { autosize(); updateSend(); });
  el.input.addEventListener("keydown", function (e) {
    // Enter sends on devices with a physical keyboard; on touch screens Enter adds a new line.
    if (e.key === "Enter" && !e.shiftKey && !e.isComposing && !window.matchMedia("(pointer:coarse)").matches) { e.preventDefault(); if (!busy) send(); }
  });
  el.send.addEventListener("click", function () { if (busy) stop(); else send(); });
  function setWeb(v) { settings.web = v; lsSet("web", v ? "1" : "0"); el.web.setAttribute("aria-pressed", v ? "true" : "false"); }
  el.web.addEventListener("click", function () { setWeb(!settings.web); toast(settings.web ? "Web search on" : "Web search off"); });
  setWeb(settings.web);

  /* ---------- photos ---------- */
  el.file.addEventListener("change", function () {
    var f = el.file.files && el.file.files[0]; el.file.value = "";
    if (!f) return;
    preparePhoto(f).then(function (p) {
      pending = p; el.previewImg.src = p.thumb; el.preview.hidden = false; updateSend();
    }, function () { toast(ERRORS.photo_unreadable); });
  });
  document.getElementById("photoBtn").addEventListener("keydown", function (e) {
    if (e.key === "Enter" || e.key === " ") { e.preventDefault(); el.file.click(); }
  });
  el.removePhoto.addEventListener("click", function () { pending = null; el.preview.hidden = true; updateSend(); });
  function loadImage(file) {
    return new Promise(function (res, rej) {
      var url = URL.createObjectURL(file), img = new Image();
      img.onload = function () { res({ img: img, url: url }); };
      img.onerror = function () { URL.revokeObjectURL(url); rej(new Error("photo_unreadable")); };
      img.src = url;
    });
  }
  function draw(img, side) {
    var w = img.naturalWidth, h = img.naturalHeight, k = Math.min(1, side / Math.max(w, h));
    var c = document.createElement("canvas"); c.width = Math.max(1, Math.round(w * k)); c.height = Math.max(1, Math.round(h * k));
    var g = c.getContext("2d"); g.fillStyle = "#fff"; g.fillRect(0, 0, c.width, c.height); g.drawImage(img, 0, 0, c.width, c.height);
    return c;
  }
  function preparePhoto(file) {
    return loadImage(file).then(function (r) {
      try {
        if (!r.img.naturalWidth) throw new Error("photo_unreadable");
        var c = draw(r.img, MAX_SIDE), q = 0.8, data = c.toDataURL("image/jpeg", q);
        while (data.length * 0.75 > MAX_JPEG_BYTES && q > 0.35) { q -= 0.12; data = c.toDataURL("image/jpeg", q); }
        var side = MAX_SIDE;
        while (data.length * 0.75 > MAX_JPEG_BYTES && side > 480) { side = Math.round(side * 0.75); data = draw(r.img, side).toDataURL("image/jpeg", 0.7); }
        var thumb = draw(r.img, THUMB_SIDE).toDataURL("image/jpeg", 0.7);
        return { dataUrl: data, thumb: thumb };
      } finally { URL.revokeObjectURL(r.url); }
    });
  }

  /* ---------- chat ---------- */
  function newChat() {
    if (busy) stop();
    chat = null; pending = null; el.preview.hidden = true; el.input.value = ""; autosize(); updateSend();
    renderChat(); renderList();
  }
  el.newBtn.addEventListener("click", newChat);
  el.drawerNew.addEventListener("click", function () { newChat(); closeDrawer(); });

  function send() {
    var text = el.input.value.trim();
    if (!text && !pending) return;
    if (!chat) {
      chat = { id: uid(), title: (text || "Photo").slice(0, 60), updated: Date.now(), messages: [] };
    }
    var m = { role: "user", content: text || DEFAULT_PHOTO_PROMPT };
    if (!text) m.auto = true;
    var photo = pending;
    if (photo) m.image = photo.thumb;
    chat.messages.push(m);
    chat.updated = Date.now();
    el.input.value = ""; autosize(); pending = null; el.preview.hidden = true;
    store.put(chat).then(loadList);
    renderChat();
    run(photo ? photo.dataUrl : null);
  }
  function retry() {
    if (busy || !chat) return;
    var ms = chat.messages;
    while (ms.length && ms[ms.length - 1].role === "assistant") ms.pop();
    if (!ms.length) return;
    store.put(chat); renderChat();
    run(null); // the full photo is not kept; a retry sends the text only
  }
  function stop() { if (busy) { busy.abort(); } }

  function requestBody(imageDataUrl) {
    var tail = chat.messages.slice(-MAX_HISTORY).map(function (m, i, a) {
      var o = { role: m.role, content: m.content || "" };
      if (imageDataUrl && i === a.length - 1 && m.role === "user") o.image = imageDataUrl;
      return o;
    });
    return JSON.stringify({ model: settings.model, web: settings.web, lang: settings.lang, messages: tail });
  }

  function run(imageDataUrl) {
    var target = chat;
    var ctl = new AbortController(); busy = ctl; updateSend();
    var node = document.createElement("div"); node.className = "msg bot streaming";
    var bubble = document.createElement("div"); bubble.className = "bubble md";
    var status = document.createElement("div"); status.className = "status";
    status.textContent = settings.web && !imageDataUrl ? "Searching the web…" : "Thinking…";
    bubble.appendChild(status); node.appendChild(bubble); el.msgs.appendChild(node); el.empty.hidden = true; toBottom(true);

    var answer = "", sources = [], notice = null, raf = 0, failed = null;
    function paint() {
      raf = 0;
      bubble.innerHTML = EveMD.render(linkCitations(answer, sources));
      toBottom(false);
    }
    function schedule() { if (!raf) raf = requestAnimationFrame(paint); }
    function finish() {
      if (raf) { cancelAnimationFrame(raf); raf = 0; }
      busy = null; updateSend();
      if (answer.trim()) {
        target.messages.push({ role: "assistant", content: answer, sources: sources, notice: notice || undefined });
        target.updated = Date.now();
        store.put(target).then(loadList);
      }
      if (chat === target) {
        renderChat();
        if (failed) showError(failed.code, failed.message);
      }
    }

    fetch(API + "/v1/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "text/event-stream", "X-Device-Id": deviceId },
      body: requestBody(imageDataUrl),
      signal: ctl.signal,
      cache: "no-store",
      referrerPolicy: "no-referrer"
    }).then(function (r) {
      if (!r.ok) {
        return r.text().then(function (t) {
          var e = null; try { e = JSON.parse(t).error; } catch (x) {}
          throw { code: (e && e.code) || ("http_" + r.status), message: e && e.message };
        });
      }
      var reader = r.body.getReader(), dec = new TextDecoder(), buf = "", event = null;
      function line(raw) {
        var l = raw.replace(/\r$/, "");
        if (!l) { event = null; return; }
        if (l.charAt(0) === ":") return;
        if (l.indexOf("event:") === 0) { event = l.slice(6).trim(); return; }
        if (l.indexOf("data:") !== 0) return;
        var data = l.slice(5).trim(), o;
        if (event === "meta") { try { o = JSON.parse(data); if (o.notice) notice = o.notice; } catch (x) {} return; }
        if (event === "sources") {
          try { o = JSON.parse(data); sources = (Array.isArray(o) ? o : []).filter(function (s) { return s && /^https?:\/\//.test(s.url || ""); }).map(function (s, i) { return { n: s.n || i + 1, title: s.title || s.url, url: s.url }; }); } catch (x) {}
          if (sources.length) status.textContent = "Reading " + sources.length + " sources…";
          return;
        }
        if (event === "error") { try { o = JSON.parse(data); } catch (x) { o = {}; } throw { code: o.code || "error", message: o.message }; }
        if (event === "done") return "done";
        if (event) return;
        if (!data || data === "[DONE]") return;
        try { o = JSON.parse(data); } catch (x) { return; }
        if (o.error) throw { code: "upstream", message: o.error.message };
        var d = o.choices && o.choices[0] && o.choices[0].delta;
        var t = d && typeof d.content === "string" ? d.content : typeof o.response === "string" ? o.response : "";
        if (t) { answer += t; schedule(); }
      }
      function pump() {
        return reader.read().then(function (res) {
          if (res.done) { buf.split("\n").forEach(line); return; }
          buf += dec.decode(res.value, { stream: true });
          var parts = buf.split("\n"); buf = parts.pop();
          for (var i = 0; i < parts.length; i++) { if (line(parts[i]) === "done") { reader.cancel().catch(function () {}); return; } }
          return pump();
        });
      }
      return pump();
    }).catch(function (e) {
      if (ctl.signal.aborted || (e && e.name === "AbortError")) return;
      if (e && e.code) failed = e;
      else failed = { code: "network" };
    }).then(finish);
  }

  /* ---------- models ---------- */
  function modelLabel() { var m = models.filter(function (x) { return x.id === settings.model; })[0]; return m ? m.label : "Auto"; }
  function renderModels() {
    el.modelLabel.textContent = modelLabel();
    el.modelList.textContent = "";
    models.forEach(function (m) {
      var li = document.createElement("li"), b = document.createElement("button");
      b.type = "button"; b.setAttribute("role", "option"); b.setAttribute("aria-selected", m.id === settings.model ? "true" : "false");
      if (m.id === settings.model) b.className = "on";
      var s = document.createElement("strong"); s.textContent = m.label; b.appendChild(s);
      if (m.note) { var n = document.createElement("small"); n.textContent = m.note; b.appendChild(n); }
      b.addEventListener("click", function () { settings.model = m.id; lsSet("model", m.id); renderModels(); el.modelSheet.hidden = true; });
      li.appendChild(b); el.modelList.appendChild(li);
    });
  }
  fetch(API + "/v1/models", { headers: { "X-Device-Id": deviceId }, referrerPolicy: "no-referrer" })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (j) {
      if (j && Array.isArray(j.models) && j.models.length) {
        models = j.models.filter(function (m) { return m && m.id; }).map(function (m) { return { id: m.id, label: m.label || m.id, note: m.note || "" }; });
        if (!models.some(function (m) { return m.id === settings.model; })) { settings.model = "auto"; lsSet("model", "auto"); }
        renderModels();
      }
    }).catch(function () {});
  el.modelBtn.addEventListener("click", function () { renderModels(); el.modelSheet.hidden = false; });
  el.modelSheet.addEventListener("click", function (e) { if (e.target === el.modelSheet) el.modelSheet.hidden = true; });
  renderModels();

  /* ---------- drawer, sheets ---------- */
  function openDrawer() {
    loadList(); el.drawer.classList.add("open"); el.drawer.setAttribute("aria-hidden", "false"); el.scrim.hidden = false;
    el.menu.setAttribute("aria-expanded", "true"); el.input.blur();
  }
  function closeDrawer() {
    el.drawer.classList.remove("open"); el.drawer.setAttribute("aria-hidden", "true"); el.scrim.hidden = true;
    el.menu.setAttribute("aria-expanded", "false");
  }
  el.menu.addEventListener("click", openDrawer);
  el.scrim.addEventListener("click", closeDrawer);
  var confirmFn = null;
  function confirmAsk(text, fn) { el.confirmText.textContent = text; confirmFn = fn; el.confirm.hidden = false; }
  el.confirmNo.addEventListener("click", function () { el.confirm.hidden = true; confirmFn = null; });
  el.confirmYes.addEventListener("click", function () { el.confirm.hidden = true; var f = confirmFn; confirmFn = null; if (f) f(); });
  el.confirm.addEventListener("click", function (e) { if (e.target === el.confirm) el.confirm.hidden = true; });
  el.deleteAll.addEventListener("click", function () {
    confirmAsk("Delete all chats in this browser?", function () { if (busy) stop(); chat = null; store.clear().then(function () { renderChat(); loadList(); }); });
  });
  el.privacyBtn.addEventListener("click", function () { closeDrawer(); el.privacySheet.hidden = false; });
  el.privacyOk.addEventListener("click", function () { lsSet("privacy", "1"); el.privacySheet.hidden = true; });
  el.lang.value = settings.lang === "bn" ? "bn" : "en";
  el.lang.addEventListener("change", function () { settings.lang = el.lang.value; lsSet("lang", settings.lang); });
  document.addEventListener("keydown", function (e) {
    if (e.key === "Escape") { closeDrawer(); el.modelSheet.hidden = true; el.confirm.hidden = true; }
  });

  /* ---------- start ---------- */
  if (lsGet("privacy", "") !== "1") el.privacySheet.hidden = false;
  loadList();
  renderChat(); updateSend();
  if ("serviceWorker" in navigator) {
    window.addEventListener("load", function () { navigator.serviceWorker.register("sw.js", { scope: "./" }).catch(function () {}); });
  }
})();
