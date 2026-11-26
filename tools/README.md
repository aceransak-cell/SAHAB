# SAHAB external research collector (Termux)

The Termux collector is a research-candidate generator. It does not write into SAHAB's private database and does not create executable skills.

## Run directly in Termux

```sh
pkg install python curl -y
curl -fL https://raw.githubusercontent.com/aceransak-cell/SAHAB/main/tools/sahab_external_trainer.py -o "$HOME/sahab_external_trainer.py"
python "$HOME/sahab_external_trainer.py"
```

If Android shared-storage access is needed for the output directory:

```sh
termux-setup-storage
```

The Markdown output is saved to `~/storage/shared/Download/` when available, otherwise to `~/Download/`.

## Providers

- Wikipedia English and Arabic MediaWiki JSON APIs.
- Stack Exchange API (Stack Overflow site).
- Crossref public works API for scholarly publication metadata.
- DuckDuckGo HTML scraping is deliberately not used: a device smoke test returned HTTP 202 with no recognizable result markup. The collector reports provider-specific errors instead of silently reporting a successful zero-result search.

## Evidence and safety

- Each item retains provider, title, source URL, evidence type and returned metadata/snippet.
- Results are untrusted candidates. Open and verify original pages before promotion.
- A zero-result run is explicitly marked as unsuccessful candidate collection.
- Do not paste credentials, private messages, contact data, screenshots or app screen contents into public search queries.
- Do not import this output into runtime assets or executable skill memory without a reviewed schema, provenance, licensing and validation.
