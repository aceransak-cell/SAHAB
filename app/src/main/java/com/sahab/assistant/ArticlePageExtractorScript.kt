package com.sahab.assistant

/**
 * DOM-only article extraction. It removes common page chrome and scores semantic
 * article containers rather than collecting every heading on the page.
 */
internal object ArticlePageExtractorScript {
    val script: String = """
        (function() {
          const excluded = [
            'nav','header','footer','aside','form','button',
            '[role="navigation"]','[role="complementary"]','[aria-hidden="true"]',
            '[class*="advert"]','[id*="advert"]','[class*="banner"]','[id*="banner"]',
            '[class*="related"]','[id*="related"]','[class*="recommend"]','[id*="recommend"]',
            '[class*="comment"]','[id*="comment"]','[class*="social"]','[id*="social"]',
            '[class*="share"]','[id*="share"]','[class*="newsletter"]','[id*="newsletter"]',
            '[class*="sidebar"]','[id*="sidebar"]','[class*="breadcrumb"]','[id*="breadcrumb"]',
            '[class*="cookie"]','[id*="cookie"]','[class*="popup"]','[id*="popup"]',
            '[class*="modal"]','[id*="modal"]'
          ].join(',');
          function cleanedText(node) {
            if (!node) return '';
            const clone = node.cloneNode(true);
            try { clone.querySelectorAll(excluded).forEach(function(el) { el.remove(); }); } catch (_) {}
            return (clone.innerText || clone.textContent || '')
              .replace(/\u00a0/g, ' ')
              .replace(/[ \t]+/g, ' ')
              .replace(/\n{3,}/g, '\n\n')
              .trim();
          }
          const selectors = [
            'article','main','[role="main"]',
            '.article-body','.article-content','.post-content','.entry-content',
            '.story-body','.article__body','.post-body','.content-article',
            '.article__content','.story-content','.post__content','.entry__content',
            '[itemprop="articleBody"]','[data-article-body]'
          ];
          const candidates = [];
          selectors.forEach(function(selector) {
            document.querySelectorAll(selector).forEach(function(node) {
              const text = cleanedText(node);
              if (text.length < 240) return;
              const paragraphs = node.querySelectorAll('p').length;
              const links = node.querySelectorAll('a').length;
              const chars = (node.innerText || '').length;
              const linkDensity = chars > 0 ? Math.min(1, links * 55 / chars) : 1;
              const score = text.length + paragraphs * 120 - linkDensity * 900;
              candidates.push({node: node, text: text, score: score});
            });
          });
          let chosen = candidates.sort(function(a,b) { return b.score-a.score; })[0];

          // Schema.org JSON-LD Article.articleBody is a standards-based fallback
          // for pages whose visible DOM does not expose a conventional article node.
          const structuredBodies = [];
          let structuredAccessRestricted = false;
          let structuredNodesVisited = 0;
          function collectStructuredArticle(value, depth) {
            if (depth > 10 || structuredNodesVisited++ > 1500 || value == null) return;
            if (Array.isArray(value)) {
              value.forEach(function(item) { collectStructuredArticle(item, depth + 1); });
              return;
            }
            if (typeof value !== 'object') return;
            if (value.isAccessibleForFree === false ||
                String(value.isAccessibleForFree).toLowerCase() === 'false') {
              structuredAccessRestricted = true;
            }
            const typeValue = value['@type'];
            const typeNames = (Array.isArray(typeValue) ? typeValue : [typeValue])
              .filter(Boolean).map(String).join(' ').toLowerCase();
            if (/article|blogposting|report/.test(typeNames) &&
                typeof value.articleBody === 'string') {
              const body = value.articleBody
                .replace(/<[^>]*>/g, ' ')
                .replace(/\u00a0/g, ' ')
                .replace(/\s+/g, ' ')
                .trim();
              if (body.length >= 240) {
                structuredBodies.push({
                  text: body,
                  title: String(value.headline || value.name || '').trim()
                });
              }
            }
            Object.keys(value).forEach(function(key) {
              if (key !== 'articleBody') collectStructuredArticle(value[key], depth + 1);
            });
          }
          document.querySelectorAll('script[type="application/ld+json"]').forEach(function(script) {
            try { collectStructuredArticle(JSON.parse(script.textContent || ''), 0); } catch (_) {}
          });
          const structuredArticle = structuredBodies.sort(function(a,b) {
            return b.text.length - a.text.length;
          })[0] || null;

          if (structuredArticle && (!chosen || structuredArticle.text.length > chosen.text.length)) {
            chosen = {node: null, text: structuredArticle.text};
          }
          if (!chosen) {
            const fallback = document.querySelector('main') || document.body;
            const text = cleanedText(fallback);
            chosen = {node: fallback, text: text};
          }

          // Mozilla Readability mutates its input document. Always parse a deep
          // clone so the page shown to the user and its lazy-loading controls stay intact.
          let readabilityResult = null;
          try {
            if (typeof window.__sahabReadability === 'function') {
              readabilityResult = new window.__sahabReadability(document.cloneNode(true), {
                charThreshold: 240,
                maxElemsToParse: 12000
              }).parse();
            }
          } catch (_) {}

          const readabilityText = readabilityResult &&
            typeof readabilityResult.textContent === 'string'
              ? readabilityResult.textContent.replace(/\u00a0/g, ' ').trim()
              : '';
          const fallbackText = String(chosen.text || '').trim();
          const readabilityIsPreferred = readabilityText.length >= 240 &&
            (!fallbackText ||
              readabilityText.length * 10 >= fallbackText.length * 6);

          let loadMoreClicked = false;
          if (chosen.node && chosen.node.querySelectorAll) {
            const moreLabels = [
              'load more','show more','continue reading','read more',
              'تحميل المزيد','عرض المزيد','اقرأ المزيد','اقرا المزيد',
              'متابعة القراءة','تابع القراءة','المزيد'
            ];
            const moreButton = Array.from(
              chosen.node.querySelectorAll('button,a[role="button"],[role="button"]')
            ).find(function(button) {
              const label = (button.innerText || button.getAttribute('aria-label') || '')
                .trim().toLowerCase().replace(/\\s+/g, ' ');
              return moreLabels.indexOf(label) >= 0 &&
                !button.dataset.sahabReadMoreClicked &&
                !button.disabled;
            });
            if (moreButton) {
              moreButton.dataset.sahabReadMoreClicked = '1';
              moreButton.click();
              loadMoreClicked = true;
            }
          }
          const titleNode = chosen.node && chosen.node.querySelector
            ? chosen.node.querySelector('h1') : null;
          const fallbackTitle = (titleNode && titleNode.innerText) ||
            (structuredArticle && structuredArticle.title) ||
            (document.querySelector('meta[property="og:title"]') || {}).content ||
            document.title || 'مقالة بدون عنوان';
          const title = readabilityIsPreferred && readabilityResult.title
            ? readabilityResult.title
            : fallbackTitle;
          const paywallSelectors = [
            '[class*="paywall"]','[id*="paywall"]',
            '[data-testid*="paywall"]','[class*="subscription-wall"]'
          ];
          const paywallNode = paywallSelectors
            .flatMap(function(selector) { return Array.from(document.querySelectorAll(selector)); })
            .find(function(node) {
              const style = window.getComputedStyle(node);
              const visible = style.display !== 'none' && style.visibility !== 'hidden' &&
                node.getBoundingClientRect().height > 0;
              const label = (node.innerText || '').toLowerCase();
              return visible && label.length > 20 &&
                /subscribe|subscription|members only|sign in to continue|اشترك|للمشتركين|سجل الدخول/.test(label);
            });
          const pageHeight = Math.max(
            document.body ? document.body.scrollHeight : 0,
            document.documentElement ? document.documentElement.scrollHeight : 0
          );
          return {
            title: String(title).trim(),
            readabilityText: readabilityText,
            fallbackText: fallbackText,
            blocked: Boolean(paywallNode || structuredAccessRestricted),
            loadMoreClicked: loadMoreClicked,
            url: location.href,
            paragraphCount: chosen.node && chosen.node.querySelectorAll
              ? chosen.node.querySelectorAll('p').length : 0,
            scrollY: window.scrollY || 0,
            viewportHeight: window.innerHeight || 0,
            documentHeight: pageHeight,
            atBottom: (window.scrollY + window.innerHeight) >= (pageHeight - 16)
          };
        })();
    """.trimIndent()
}
