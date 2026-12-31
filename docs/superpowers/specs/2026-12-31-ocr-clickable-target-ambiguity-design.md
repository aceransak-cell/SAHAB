# OCR Clickable Target Ambiguity Design

## Intent
Harden the final OCR-to-Accessibility mapping boundary. The current mapper keys clickable buckets only by screen bounds and chooses the first smallest container containing an OCR line center. Two different clickable nodes with identical or equal-area bounds can therefore be conflated or resolved by traversal order.

## Goals
- Give each clickable node a per-traversal identity based on its path in the captured Accessibility tree, not bounds alone.
- Choose a containing clickable node only when exactly one eligible node has the smallest containing area.
- Reject ambiguous equal-area containers rather than depending on traversal order.
- Fail closed on invalid display metrics, OCR mean confidence, line confidence, and mapped centers.
- Detect candidate traversal truncation instead of silently selecting from a partial set.
- Preserve fresh-node/package/bounds checks and the existing ScreenTargetMatcher.
- Keep OCR descriptive-only; only the selected live Accessibility node can be acted upon.

## Non-goals
- Change OCR recognition, text normalization, target scoring, gesture dispatch, or postcondition verification.
- Add a new UI automation framework or dependency.
- Tap OCR coordinates directly or allow visual/OCR evidence to authorize actions.

## Approaches
1. Keep bounds as identity and select the first smallest containing node: rejected because traversal order can hide ambiguity and conflate distinct clickable nodes.
2. Select the smallest candidate and break equal-area ties by depth/order: rejected because order/depth is not proof of semantic ownership.
3. Preserve per-node traversal identity and require a unique smallest containing candidate: selected because it is deterministic, conservative, and fits the existing Accessibility tree traversal.

## Design
Add pure Kotlin `OcrClickableTargetPolicy.selectContainingCenter(candidates, x, y)`. It accepts at most 400 candidates, filters blank identity, invalid bounds, invisible/disabled/password targets, and candidates not containing the point. It chooses the smallest containing rectangle only if exactly one candidate has that area. Conflicting duplicate identities or equal-area ambiguity return null.

The Android mapper assigns each node a root-to-child-index path during traversal. It validates display width/height and density, rejects OCR mean confidence outside 35..100 and line confidence outside finite 72..100, computes centers using overflow-safe arithmetic, and rejects centers outside the display. Traversal is bounded to 400 clickable nodes, 2,000 visited nodes, and depth 30; exceeding any limit fails closed. Buckets are keyed by node path; final live-node package/visibility/enabled/password/bounds checks remain in place.

## Constraints
- Kotlin 2.0.21 and Android APIs already used by SAHAB.
- No new dependencies, permissions, network calls, persistence, or diagnostics.
- No action is dispatched by the policy; it only identifies a unique live Accessibility candidate.
