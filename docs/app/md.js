/* NymAsk web: a small, safe Markdown renderer (no dependencies). Escapes all HTML first; links are http(s) only. */
(function (g) {
  "use strict";
  function esc(s) {
    return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&#39;");
  }
  function safeUrl(u) {
    u = u.trim().replace(/^<|>$/g, "");
    return /^https?:\/\//i.test(u) ? u : null;
  }
  // Inline: code spans, links, bare URLs, bold, italic, strike. Input is raw text; output is HTML.
  function inline(src) {
    var out = "", holders = [];
    function hold(html) { holders.push(html); return "\u0000" + (holders.length - 1) + "\u0000"; }
    var s = src;
    // code spans first
    s = s.replace(/`([^`\n]+)`/g, function (_, c) { return hold("<code>" + esc(c) + "</code>"); });
    // [text](url)
    s = s.replace(/\[((?:\\\]|[^\]])+)\]\(([^)\s]+(?:\([^)\s]*\))?[^)\s]*)(?:\s+"[^"]*")?\)/g, function (m, t, u) {
      var url = safeUrl(u);
      if (!url) return m;
      var label = t.replace(/\\([\[\]])/g, "$1");
      var cite = /^\[\d{1,2}\]$/.test(label);
      return hold('<a href="' + esc(url) + '" target="_blank" rel="noopener noreferrer"' + (cite ? ' class="cite"' : "") + ">" + (cite ? esc(label) : inlineNoLinks(label)) + "</a>");
    });
    // bare URLs
    s = s.replace(/(^|[\s(])(https?:\/\/[^\s<>()\u0000]+[^\s<>().,;:!?'"\u0000])/g, function (_, pre, u) {
      return pre + hold('<a href="' + esc(u) + '" target="_blank" rel="noopener noreferrer">' + esc(u) + "</a>");
    });
    out = emph(esc(s));
    return out.replace(/\u0000(\d+)\u0000/g, function (_, i) { return holders[+i]; });
  }
  function inlineNoLinks(t) { return emph(esc(t)); }
  function emph(h) {
    return h
      .replace(/\*\*\*([^*\n]+)\*\*\*/g, "<strong><em>$1</em></strong>")
      .replace(/\*\*([^*\n]+?)\*\*/g, "<strong>$1</strong>")
      .replace(/__([^_\n]+?)__/g, "<strong>$1</strong>")
      .replace(/(^|[^*\w])\*([^*\s][^*\n]*?)\*(?!\w)/g, "$1<em>$2</em>")
      .replace(/(^|[^_\w])_([^_\s][^_\n]*?)_(?!\w)/g, "$1<em>$2</em>")
      .replace(/~~([^~\n]+)~~/g, "<del>$1</del>");
  }
  function splitRow(line) {
    var l = line.trim().replace(/^\|/, "").replace(/\|$/, "");
    // No regex lookbehind: older iOS Safari cannot parse it.
    return l.replace(/\\\|/g, "\u0001").split("|").map(function (c) { return c.trim().replace(/\u0001/g, "|"); });
  }
  function render(md) {
    var lines = String(md || "").replace(/\r\n?/g, "\n").split("\n");
    var html = [], i = 0, para = [];
    function flush() { if (para.length) { html.push("<p>" + para.map(inline).join("<br>") + "</p>"); para = []; } }
    while (i < lines.length) {
      var line = lines[i];
      var fence = /^\s*(```|~~~)\s*([\w+#.-]*)\s*$/.exec(line);
      if (fence) {
        flush();
        var code = []; i++;
        while (i < lines.length && !new RegExp("^\\s*" + fence[1] + "\\s*$").test(lines[i])) code.push(lines[i++]);
        i++;
        html.push("<pre><code>" + esc(code.join("\n")) + "</code></pre>");
        continue;
      }
      if (/^\s*$/.test(line)) { flush(); i++; continue; }
      var h = /^(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
      if (h) { flush(); var lv = Math.min(h[1].length + 1, 4); html.push("<h" + lv + ">" + inline(h[2]) + "</h" + lv + ">"); i++; continue; }
      if (/^\s*([-*_])(\s*\1){2,}\s*$/.test(line)) { flush(); html.push("<hr>"); i++; continue; }
      if (/^\s*>/.test(line)) {
        flush(); var q = [];
        while (i < lines.length && /^\s*>/.test(lines[i])) q.push(lines[i++].replace(/^\s*>\s?/, ""));
        html.push("<blockquote>" + render(q.join("\n")) + "</blockquote>");
        continue;
      }
      if (/\|/.test(line) && i + 1 < lines.length && /^\s*\|?\s*:?-{2,}:?\s*(\|\s*:?-{2,}:?\s*)*\|?\s*$/.test(lines[i + 1])) {
        flush();
        var head = splitRow(line); i += 2;
        var t = "<div class=\"tw\"><table><thead><tr>" + head.map(function (c) { return "<th>" + inline(c) + "</th>"; }).join("") + "</tr></thead><tbody>";
        while (i < lines.length && /\|/.test(lines[i]) && !/^\s*$/.test(lines[i])) {
          var cells = splitRow(lines[i++]);
          t += "<tr>" + head.map(function (_, k) { return "<td>" + inline(cells[k] || "") + "</td>"; }).join("") + "</tr>";
        }
        html.push(t + "</tbody></table></div>");
        continue;
      }
      var li = /^(\s*)([-*+]|\d{1,3}[.)])\s+/.exec(line);
      if (li) {
        flush();
        var ordered = /\d/.test(li[2]);
        var start = ordered ? parseInt(li[2], 10) : 1;
        var items = [], cur = null, baseIndent = li[1].length;
        while (i < lines.length) {
          var l2 = lines[i];
          var m2 = /^(\s*)([-*+]|\d{1,3}[.)])\s+(.*)$/.exec(l2);
          if (m2 && m2[1].length <= baseIndent + 1 && (/\d/.test(m2[2]) === ordered)) { cur = [m2[3]]; items.push(cur); i++; continue; }
          if (/^\s*$/.test(l2)) {
            var nx = lines[i + 1];
            if (nx !== undefined && (/^\s{2,}\S/.test(nx) || (/^(\s*)([-*+]|\d{1,3}[.)])\s+/.test(nx) && (/\d/.test((/^(\s*)([-*+]|\d{1,3}[.)])/.exec(nx) || [])[2] || "") === ordered)))) { i++; continue; }
            break;
          }
          if (/^\s+\S/.test(l2) && cur) { cur.push(l2.replace(/^\s{1,4}/, "")); i++; continue; }
          if (cur && !/^(#{1,6}\s|```|~~~|\s*>)/.test(l2) && !(m2)) { cur.push(l2); i++; continue; }
          break;
        }
        var tag = ordered ? "ol" : "ul";
        html.push("<" + tag + (ordered && start !== 1 ? ' start="' + start + '"' : "") + ">" + items.map(function (it) {
          var nested = it.slice(1).some(function (x) { return /^\s*([-*+]|\d{1,3}[.)])\s+/.test(x) || /^\s*```/.test(x); });
          return "<li>" + (nested ? inline(it[0]) + render(it.slice(1).join("\n")) : it.map(inline).join("<br>")) + "</li>";
        }).join("") + "</" + tag + ">");
        continue;
      }
      para.push(line.trim());
      i++;
    }
    flush();
    return html.join("");
  }
  g.EveMD = { render: render, escape: esc };
})(window);
