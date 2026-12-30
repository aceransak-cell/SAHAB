# SAHAB Agent Runtime — Implementation Batch 01

**Branch:** main  
**Scope:** first native Android implementation slice for the agent layer and Python content-agent migration.

## Delivered in this batch

- Typed agent task, result, evidence and capability contracts.
- Deterministic coordinator routing across device, research, vision, knowledge, document and content roles.
- Capability catalog that labels integrations as available, partial or planned instead of implying every agent is complete.
- Agent safety boundary: agent/model results never authorize Accessibility actions.
- Bounded RSS 2.0 / Atom reader: HTTPS only, redirect limit, 1 MB response limit, 30 entries, bounded text and timeouts.
- Image-license reuse policy: CC0/public domain and approved CC BY / CC BY-SA require provenance; NC/ND and reserved rights are rejected; unknown metadata requires review.
- Content production workflow planner covering research, source review, script, storyboard, image rights, Android system TTS, captions, video composition, human review, export and publishing.
- Learning promotion gate that rejects private payloads, stale postconditions, unknown app identity, ambiguous outcomes and failures.
- Agent dashboard in the main tools panel, with RSS feed inspection and content workflow planning.
- Unit-test source for routing, image-license policy and content workflow gates.

## Python migration mapping

| Python responsibility | Native SAHAB implementation | Status |
|---|---|---|
| research.py RSS path | RssResearchAgent | First bounded RSS/Atom reader implemented |
| research.py browser path | Existing WebView/article and Gemini/DeepSeek research adapters | Reuse existing Android systems; no Chrome CDP |
| llm.py / writer.py | Existing research providers + typed agent contracts | Provider-neutral routing foundation; full script generation not yet wired |
| images.py Wikimedia Commons | ImageLicensePolicy | License decision gate implemented; Wikimedia API search/download not yet wired |
| voice.py Piper / XTTS | Android system TextToSpeech | Repository speech-engine restriction preserved; no external engine added |
| video.py | ContentProductionPlanner | Workflow plan implemented; Media3 composition/export not yet implemented |
| publish.py | Explicit publishing stage | YouTube OAuth/Data API not yet implemented; no browser automation |
| Agent skills / memory | AgentLearningGate + existing SkillLearningPolicy | Safe promotion decision implemented; durable evidence store integration remains |

## Important limitations

This is an implementation batch, not a claim that all six specialist agents are production-complete. Device control, screen perception, notebook retrieval and PDF reading continue to use existing SAHAB implementations; their services have not been replaced by new independent agents in this batch. The content agent currently creates a gated workflow plan, but does not yet synthesize a complete script, render a video or publish it.

No new third-party runtime dependency was added. In particular, Piper and XTTS were not added, and Media3 was not yet added. This avoids introducing a large unqualified binary or violating the existing speech-engine restriction.

## Verification

- Source files and integration points were reviewed against the current main tree and AGENTS.md.
- Unit-test source was added.
- Build, unit tests, lint, APK creation, GitHub Actions and device execution were not run.
- Therefore compile/runtime success is not claimed.
