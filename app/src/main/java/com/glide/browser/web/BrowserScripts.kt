package com.glide.browser.web

/**
 * JavaScript injected into pages after they finish loading.
 * ATTACH_JS reports page state (title, colors, manifest, favicons) and scroll
 * direction to [BrowserController] through the GlideNative bridge.
 * READER_JS extracts the main article for reading mode.
 */
object BrowserScripts {
    const val ATTACH_JS = """(function() {
  if (window.__glide) { window.__glide.attach(); return; }

  var lastStateAt = 0;
  var stateTimer = 0;
  var scrollTicking = false;

  function clamp(value, low, high) {
    return Math.max(low, Math.min(high, value));
  }

  function parseAnyColor(value) {
    if (!value) return null;
    var str = String(value).trim().toLowerCase();
    if (str === "transparent") return { r: 0, g: 0, b: 0, a: 0 };
    var parts, match;

    match = str.match(/^rgba?\(([^)]+)\)/);
    if (match) {
      parts = match[1].split(/[\s,\/]+/).filter(function(p) { return p.length > 0; });
      if (parts.length >= 3) {
        var r = parseFloat(parts[0]);
        var g = parseFloat(parts[1]);
        var b = parseFloat(parts[2]);
        var a = 1;
        if (parts.length >= 4) {
          a = parts[3].indexOf("%") >= 0 ? parseFloat(parts[3]) / 100 : parseFloat(parts[3]);
        }
        if (!isNaN(r) && !isNaN(g) && !isNaN(b)) {
          return { r: r, g: g, b: b, a: isNaN(a) ? 1 : clamp(a, 0, 1) };
        }
      }
    }

    match = str.match(/^color\(srgb\s+([\d.]+)\s+([\d.]+)\s+([\d.]+)(?:\s*\/\s*([\d.]+%?))?\)/);
    if (match) {
      var cr = parseFloat(match[1]) * 255;
      var cg = parseFloat(match[2]) * 255;
      var cb = parseFloat(match[3]) * 255;
      var ca = 1;
      if (match[4]) {
        ca = match[4].indexOf("%") >= 0 ? parseFloat(match[4]) / 100 : parseFloat(match[4]);
      }
      if (!isNaN(cr) && !isNaN(cg) && !isNaN(cb)) {
        return { r: cr, g: cg, b: cb, a: isNaN(ca) ? 1 : clamp(ca, 0, 1) };
      }
    }

    match = str.match(/^#([0-9a-f]{3}|[0-9a-f]{6}|[0-9a-f]{8})/);
    if (match) {
      var hex = match[1];
      if (hex.length === 3) {
        return {
          r: parseInt(hex.charAt(0) + hex.charAt(0), 16),
          g: parseInt(hex.charAt(1) + hex.charAt(1), 16),
          b: parseInt(hex.charAt(2) + hex.charAt(2), 16),
          a: 1
        };
      }
      return {
        r: parseInt(hex.substring(0, 2), 16),
        g: parseInt(hex.substring(2, 4), 16),
        b: parseInt(hex.substring(4, 6), 16),
        a: hex.length === 8 ? parseInt(hex.substring(6, 8), 16) / 255 : 1
      };
    }
    return null;
  }

  function toHex(color) {
    function channel(value) {
      var n = Math.round(clamp(value, 0, 255));
      var h = n.toString(16);
      return h.length < 2 ? "0" + h : h;
    }
    return "#" + channel(color.r) + channel(color.g) + channel(color.b);
  }

  function opaqueColorFor(el) {
    for (var node = el; node && node.nodeType === 1; node = node.parentElement) {
      var style = getComputedStyle(node);
      var bg = parseAnyColor(style.backgroundColor);
      if (bg && bg.a >= 0.85) return { color: bg, owner: node };
      if (style.backgroundImage && style.backgroundImage !== "none") {
        var matches = style.backgroundImage.match(/rgba?\([^)]*\)|color\([^)]*\)/g) || [];
        for (var i = 0; i < matches.length; i++) {
          var gc = parseAnyColor(matches[i]);
          if (gc && gc.a >= 0.5) return { color: gc, owner: node };
        }
      }
    }
    return null;
  }

  function isFixedNav(el) {
    for (var node = el; node && node.nodeType === 1; node = node.parentElement) {
      if (node === document.body || node === document.documentElement) break;
      var style = getComputedStyle(node);
      if (style.position === "fixed" || style.position === "sticky") {
        var rect = node.getBoundingClientRect();
        if (rect.top <= 2 && rect.width >= window.innerWidth * 0.45 && rect.height > 0 && rect.height <= window.innerHeight * 0.5) {
          return true;
        }
      }
    }
    return false;
  }

  function topColor(counts) {
    var best = "";
    var bestCount = 0;
    for (var key in counts) {
      if (Object.prototype.hasOwnProperty.call(counts, key) && counts[key] > bestCount) {
        best = key;
        bestCount = counts[key];
      }
    }
    return best;
  }

  function sampleChromeColor() {
    var width = window.innerWidth || 0;
    var height = window.innerHeight || 0;
    if (!width || !height) return "";
    var xs = [0.5, 0.3, 0.7];
    var fixedCounts = {};
    var anyCounts = {};
    for (var i = 0; i < xs.length; i++) {
      var stack = [];
      try {
        stack = document.elementsFromPoint(width * xs[i], 2) || [];
      } catch (error) {
        stack = [];
      }
      for (var j = 0; j < stack.length; j++) {
        var el = stack[j];
        var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        if (!rect || rect.width <= 0 || rect.height <= 0) continue;
        var found = opaqueColorFor(el);
        if (found) {
          var hex = toHex(found.color);
          if (isFixedNav(el) || isFixedNav(found.owner)) {
            fixedCounts[hex] = (fixedCounts[hex] || 0) + 1;
          }
          anyCounts[hex] = (anyCounts[hex] || 0) + 1;
          break;
        }
      }
    }

    var fixed = topColor(fixedCounts);
    if (fixed) return fixed;

    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta && meta.content) {
      var mc = parseAnyColor(meta.content);
      if (mc && mc.a >= 0.5) return toHex(mc);
    }

    var top = topColor(anyCounts);
    if (top) return top;

    var body = document.body ? opaqueColorFor(document.body) : null;
    if (body) return toHex(body.color);
    return "";
  }

  function cleanTitle(value) {
    return String(value || "").replace(/\s+/g, " ").trim().slice(0, 200);
  }

  function collect() {
    var manifest = "";
    var icons = [];
    var links = document.querySelectorAll("link[rel]");
    for (var i = 0; i < links.length; i++) {
      var link = links[i];
      var rel = String(link.getAttribute("rel") || "").toLowerCase();
      var href = link.href || "";
      if (!href) continue;
      if (!manifest && rel.split(/\s+/).indexOf("manifest") >= 0) manifest = href;
      if (rel.indexOf("icon") >= 0 || rel.indexOf("apple-touch-icon") >= 0 || rel.indexOf("mask-icon") >= 0) {
        if (icons.length < 8) {
          icons.push({
            href: href,
            sizes: link.getAttribute("sizes") || "",
            type: link.getAttribute("type") || "",
            rel: rel
          });
        }
      }
    }

    var title = cleanTitle(document.title);
    if (!title) {
      var og = document.querySelector('meta[property="og:title"]');
      if (og && og.content) title = cleanTitle(og.content);
    }

    var pageColor = "";
    var bodyColor = document.body ? opaqueColorFor(document.body) : null;
    if (bodyColor) pageColor = toHex(bodyColor.color);

    return {
      type: "state",
      url: location.href,
      title: title,
      manifest: manifest,
      icons: icons,
      chromeColor: sampleChromeColor(),
      pageColor: pageColor
    };
  }

  function sendState() {
    try {
      if (window.GlideNative && window.GlideNative.postMessage) {
        window.GlideNative.postMessage(JSON.stringify(collect()));
      }
    } catch (error) {}
  }

  function scheduleState(delay) {
    clearTimeout(stateTimer);
    stateTimer = setTimeout(sendState, delay);
  }

  function onScroll() {
    if (scrollTicking) return;
    scrollTicking = true;
    window.requestAnimationFrame(function() {
      scrollTicking = false;
      try {
        if (window.GlideNative && window.GlideNative.postMessage) {
          var y = window.scrollY || 0;
          window.GlideNative.postMessage(JSON.stringify({ type: "scroll", y: y, atTop: y <= 2 }));
        }
      } catch (error) {}
      var now = Date.now();
      if (now - lastStateAt > 300) {
        lastStateAt = now;
        sendState();
      }
    });
  }

  function openTab(url) {
    try {
      if (window.GlideNative && window.GlideNative.postMessage) {
        window.GlideNative.postMessage(JSON.stringify({ type: "openTab", url: url }));
      }
    } catch (error) {}
  }

  function attach() {
    if (!window.__glideBound) {
      window.addEventListener("scroll", onScroll, { passive: true });
      window.addEventListener("resize", function() { scheduleState(150); }, { passive: true });
      window.addEventListener("load", function() { scheduleState(60); scheduleState(900); }, { once: true });
      window.addEventListener("popstate", function() { scheduleState(200); });
      window.addEventListener("hashchange", function() { scheduleState(200); });

      document.addEventListener("click", function(event) {
        var target = event.target;
        var anchor = target && target.closest ? target.closest("a[href]") : null;
        if (!anchor) return;
        var linkTarget = String(anchor.getAttribute("target") || "").toLowerCase();
        if ((linkTarget && linkTarget !== "_self") || event.ctrlKey || event.metaKey || event.shiftKey) {
          var href = anchor.href;
          if (href && /^https?:/i.test(href)) {
            event.preventDefault();
            event.stopPropagation();
            openTab(href);
          }
        }
      }, true);

      window.open = function(url) {
        if (url) {
          try {
            var absolute = new URL(String(url), location.href).href;
            if (/^https?:/i.test(absolute)) openTab(absolute);
          } catch (error) {}
        }
        return null;
      };
      window.__glideBound = true;
    }

    lastStateAt = Date.now();
    sendState();
    scheduleState(400);
    scheduleState(1500);
  }

  window.__glide = { attach: attach, collect: collect };
  attach();
})();"""

    const val READER_JS = """(function() {
  function clean(value) {
    return String(value || "").replace(/\s+/g, " ").trim();
  }

  var unwanted = "script,style,noscript,iframe,svg,canvas,video,audio,form,button,input,select,textarea,nav,aside,footer,header,[role='navigation'],[role='complementary'],[role='banner'],[role='contentinfo'],[aria-hidden='true'],.advertisement,.ads,.ad,.sidebar,.comments,.comment,.share,.social,.related,.newsletter,.cookie,.popup,.modal";

  function score(el) {
    if (!el) return -1;
    var text = el.innerText || "";
    if (text.length < 140) return -1;
    var paragraphs = el.querySelectorAll("p");
    var value = paragraphs.length * 22 + Math.min(text.length, 30000) / 45;
    var links = el.querySelectorAll("a");
    var linkText = 0;
    for (var i = 0; i < links.length; i++) linkText += (links[i].innerText || "").length;
    value -= (linkText / Math.max(text.length, 1)) * 40;
    return value;
  }

  var selectors = "article, main, [role='main'], [itemprop='articleBody'], .post-content, .article-content, .entry-content, .article-body, .post-body, .story-body, #content, .content";
  var nodes = document.querySelectorAll(selectors);
  var best = null;
  var bestScore = -1;
  for (var i = 0; i < nodes.length; i++) {
    var candidateScore = score(nodes[i]);
    if (candidateScore > bestScore) {
      bestScore = candidateScore;
      best = nodes[i];
    }
  }
  if (!best || bestScore < 8) {
    var bodyScore = score(document.body);
    if (bodyScore > bestScore) best = document.body;
  }

  var title = "";
  var heading = (best && best.querySelector ? best.querySelector("h1") : null) || document.querySelector("h1");
  if (heading) title = clean(heading.innerText);
  if (!title) {
    var og = document.querySelector('meta[property="og:title"]');
    if (og) title = clean(og.content);
  }
  if (!title) title = clean(document.title);

  var byline = "";
  var authorMeta = document.querySelector('meta[name="author"]');
  if (authorMeta) byline = clean(authorMeta.content).slice(0, 120);
  if (!byline && best) {
    var author = best.querySelector("[rel='author'], .byline, .author, .post-author");
    if (author) byline = clean(author.innerText).slice(0, 120);
  }
  if (!byline) {
    var docAuthor = document.querySelector("[rel='author']");
    if (docAuthor) byline = clean(docAuthor.innerText).slice(0, 120);
  }

  var site = clean(location.hostname.replace(/^www\./, ""));
  if (!best) {
    return JSON.stringify({ title: title, byline: byline, siteName: site, blocks: [] });
  }

  var root = best;
  if (best === document.body) {
    var children = best.children;
    var densest = null;
    var densestScore = -1;
    for (var k = 0; k < children.length; k++) {
      var childScore = score(children[k]);
      if (childScore > densestScore) {
        densestScore = childScore;
        densest = children[k];
      }
    }
    if (densest && densestScore > 8) root = densest;
  }

  var clone = root.cloneNode(true);
  try {
    var junk = clone.querySelectorAll(unwanted);
    for (var r = 0; r < junk.length; r++) junk[r].remove();
  } catch (error) {}

  var elements = clone.querySelectorAll("h2, h3, h4, p, li, blockquote");
  var blocks = [];
  var seen = {};
  var total = 0;

  for (var j = 0; j < elements.length && blocks.length < 120; j++) {
    var el = elements[j];
    var tag = el.tagName.toLowerCase();
    if (tag === "li" && el.querySelector("p, li")) continue;
    if (tag === "blockquote" && el.querySelector("p, blockquote")) continue;

    var text = clean(el.textContent);
    if (text.length < 2 || text.length > 2000) continue;

    var type = "p";
    if (tag === "h2" || tag === "h3") type = "h2";
    else if (tag === "h4") type = "h3";
    else if (tag === "li") type = "li";
    else if (tag === "blockquote" || el.closest("blockquote")) type = "quote";
    if (type === "h2" && text.length > 140) type = "p";

    var key = type + "|" + text;
    if (seen[key]) continue;
    seen[key] = true;
    if (total + text.length > 40000) break;
    total += text.length;
    blocks.push({ type: type, text: text });
  }

  if (!blocks.length) {
    var fallback = clean(best.textContent).slice(0, 4000);
    if (fallback) blocks.push({ type: "p", text: fallback });
  }

  return JSON.stringify({
    title: title || "Reading mode",
    byline: byline,
    siteName: site,
    blocks: blocks
  });
})()"""
}
