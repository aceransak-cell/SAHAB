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
            '.story-body','.article__body','.post-body','.content-article'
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
          if (!chosen) {
            const fallback = document.querySelector('main') || document.body;
            const text = cleanedText(fallback);
            chosen = {node: fallback, text: text};
          }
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
          const title = (titleNode && titleNode.innerText) ||
            (document.querySelector('meta[property="og:title"]') || {}).content ||
            document.title || 'مقالة بدون عنوان';
          const text = chosen.text || '';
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
            text: text,
            blocked: Boolean(paywallNode),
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
