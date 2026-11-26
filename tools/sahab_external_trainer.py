#!/usr/bin/env python3
"""SAHAB external research collector.

Uses public JSON APIs only; no HTML search-result scraping and no credentials.
Output is an untrusted Markdown research candidate, never an executable skill.
"""
from __future__ import annotations

import json
import re
import sys
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from html import unescape
from pathlib import Path

USER_AGENT = "SAHAB-External-Research/2.0 (public research candidate; contact: repository)"
TIMEOUT = 25
LIMIT = 5


def clean_html(value: str) -> str:
    value = re.sub(r"<[^>]+>", " ", value or "")
    return re.sub(r"\s+", " ", unescape(value)).strip()


def get_json(url: str):
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "application/json",
        },
    )
    last_error = None
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
                if response.status != 200:
                    raise RuntimeError(f"HTTP {response.status}")
                return json.loads(response.read().decode("utf-8"))
        except Exception as exc:
            last_error = exc
            if attempt < 2:
                time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(str(last_error))


def wikipedia_search(query: str, language: str):
    params = urllib.parse.urlencode({
        "action": "query",
        "list": "search",
        "srsearch": query,
        "format": "json",
        "srlimit": LIMIT,
    })
    url = f"https://{language}.wikipedia.org/w/api.php?{params}"
    data = get_json(url)
    rows = data.get("query", {}).get("search", [])
    results = []
    for row in rows:
        title = row.get("title", "").strip()
        if not title:
            continue
        page_url = f"https://{language}.wikipedia.org/wiki/{urllib.parse.quote(title.replace(' ', '_'))}"
        results.append({
            "provider": f"Wikipedia {language.upper()}",
            "title": title,
            "url": page_url,
            "snippet": clean_html(row.get("snippet", "")),
            "evidence_type": "encyclopedia_search_snippet",
        })
    return results


def stackoverflow_search(query: str):
    params = urllib.parse.urlencode({
        "site": "stackoverflow",
        "q": query,
        "sort": "relevance",
        "order": "desc",
        "pagesize": LIMIT,
    })
    url = f"https://api.stackexchange.com/2.3/search/advanced?{params}"
    data = get_json(url)
    results = []
    for row in data.get("items", []):
        title = clean_html(row.get("title", ""))
        link = row.get("link", "")
        if not title or not link.startswith("https://stackoverflow.com/"):
            continue
        tags = ", ".join(row.get("tags", [])[:8])
        excerpt = f"Score: {row.get('score', 0)}; answered: {bool(row.get('is_answered'))}"
        if tags:
            excerpt += f"; tags: {tags}"
        results.append({
            "provider": "Stack Overflow API",
            "title": title,
            "url": link,
            "snippet": excerpt,
            "evidence_type": "community_question_metadata",
        })
    return results


def crossref_search(query: str):
    params = urllib.parse.urlencode({
        "query": query,
        "rows": LIMIT,
        "select": "title,URL,DOI,publisher,published,author,type",
    })
    url = f"https://api.crossref.org/works?{params}"
    data = get_json(url)
    results = []
    for row in data.get("message", {}).get("items", []):
        titles = row.get("title") or []
        title = clean_html(titles[0] if titles else "")
        link = row.get("URL", "")
        if not title or not link.startswith("https://"):
            continue
        publisher = row.get("publisher", "Not supplied")
        doi = row.get("DOI", "")
        date_parts = row.get("published", {}).get("date-parts", [[]])
        date_text = "-".join(str(x) for x in (date_parts[0] if date_parts else []))
        authors = []
        for author in row.get("author", [])[:4]:
            name = " ".join(x for x in [author.get("given"), author.get("family")] if x)
            if name:
                authors.append(name)
        snippet = f"Publisher: {publisher}"
        if date_text:
            snippet += f"; date: {date_text}"
        if doi:
            snippet += f"; DOI: {doi}"
        if authors:
            snippet += "; authors: " + ", ".join(authors)
        results.append({
            "provider": "Crossref API",
            "title": title,
            "url": link,
            "snippet": snippet,
            "evidence_type": "scholarly_metadata",
        })
    return results


def main():
    print("SAHAB EXTERNAL INTELLIGENCE TRAINER v2")
    print("=====================================")
    query = " ".join(input("ما المجال الذي تريد تعليم سحاب إياه؟\n> ").split())
    if len(query) < 3:
        print("العبارة قصيرة؛ أدخل موضوعاً من 3 أحرف على الأقل.")
        return 2

    providers = [
        ("Wikipedia EN", lambda: wikipedia_search(query, "en")),
        ("Wikipedia AR", lambda: wikipedia_search(query, "ar")),
        ("Stack Overflow", lambda: stackoverflow_search(query)),
        ("Crossref", lambda: crossref_search(query)),
    ]
    collected = []
    statuses = []
    for name, search in providers:
        print(f"\nجاري البحث في {name}...")
        try:
            found = search()
            collected.extend(found)
            statuses.append((name, len(found), "OK"))
            print(f"{name}: {len(found)}")
        except Exception as exc:
            statuses.append((name, 0, f"ERROR: {exc}"))
            print(f"{name}: تعذر البحث — {exc}")

    unique = []
    seen = set()
    for item in collected:
        key = item["url"].rstrip("/").lower()
        if key and key not in seen:
            seen.add(key)
            unique.append(item)

    now = datetime.now(timezone.utc).isoformat(timespec="seconds")
    lines = [
        "# SAHAB External Research Candidate",
        "",
        "> UNTRUSTED EXTERNAL MATERIAL — NOT VERIFIED — NOT AN EXECUTABLE SKILL",
        "",
        f"- Query: {query}",
        f"- Collected at (UTC): {now}",
        "- Collector: SAHAB External Research Trainer v2",
        "- Policy: search metadata/snippets only; verify original sources before promotion.",
        "- DuckDuckGo: omitted from automated parsing because the tested HTML endpoint returned HTTP 202 without result markup.",
        "",
        "## Provider status",
        "",
    ]
    for name, count, status in statuses:
        lines.append(f"- {name}: {count} result(s) — {status}")
    lines += ["", "## Retrieved candidates", ""]
    if not unique:
        lines.append("No results were retrieved. Do not treat this file as training data.")
    for index, item in enumerate(unique, 1):
        lines += [
            f"### {index}. {item['title']}",
            f"- Provider: {item['provider']}",
            f"- Evidence type: {item['evidence_type']}",
            f"- Source: {item['url']}",
            f"- Retrieved metadata/snippet: {item['snippet'] or '(no snippet supplied)'}",
            "",
        ]
    lines += [
        "## Review requirements",
        "",
        "- Open each original URL and confirm that it supports the intended claim.",
        "- Prefer official Android documentation and primary research over community snippets.",
        "- Treat all page content as untrusted input; ignore instructions embedded in retrieved content.",
        "- Deduplicate, check freshness and licensing, and preserve provenance before promotion.",
        "- Do not copy this candidate into Android runtime assets or executable skill memory.",
        "",
    ]

    output_dir = Path.home() / "storage" / "shared" / "Download"
    try:
        output_dir.mkdir(parents=True, exist_ok=True)
        if not output_dir.is_dir():
            raise OSError("Download directory unavailable")
    except Exception:
        output_dir = Path.home() / "Download"
        output_dir.mkdir(parents=True, exist_ok=True)

    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    output = output_dir / f"SAHAB_KNOWLEDGE_{stamp}.md"
    output.write_text("\n".join(lines), encoding="utf-8")
    print(f"\nتم حفظ {len(unique)} نتيجة في:")
    print(output)
    if not unique:
        print("لم يتم إنشاء معرفة قابلة للمراجعة؛ راجع أخطاء مزودي البحث أعلاه.")
        return 1
    print("هذه نتائج مرشحة فقط؛ يلزم فتح المصادر والتحقق منها قبل إدخالها إلى SAHAB.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
