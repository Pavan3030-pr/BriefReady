# BriefReady — product interface design

## Design references

- [Primer split-page layout](https://primer.style/product/getting-started/foundations/layout/) — list/detail structure and evidence inspection.
- [shadcn/ui sidebar blocks](https://ui.shadcn.com/blocks/sidebar) — consistent application navigation and compact controls.
- [Untitled UI React components](https://untitledui.com/react/components) — form hierarchy, spacing and control consistency.

The implementation is original React and CSS adapted to BriefReady's actual review workflow. No paid template, third-party component bundle, remote font, fabricated statistic or decorative chart is included.

## Design decisions

The original source and evidence stay in a single left pane; opening evidence moves the verified excerpt ahead of the source editor, rather than below a long form. The review section navigation and findings occupy the adjacent document surface. At narrower widths the navigation becomes a wrapping row, and at phone widths the source and review are stacked in DOM order. This preserves keyboard order and the existing explicit evidence-focus and return-focus behavior.

The review status is the only prominent warning surface. Counts are a compact navigation row instead of dashboard KPI cards. The warm-neutral theme uses plum for primary actions, amber for unresolved decisions and red for errors. Use text labels rather than color alone. No automatic approval is implied. The empty workspace guides a three-step workflow instead of showing fake data.

The stylesheet is consolidated into one maintainable design system. Existing input labels, review controls, consent, checklist, exports, evidence, checkpoint and history semantics are preserved.

## Verification required before design sign-off

- Browser acceptance, including source highlighting and copy/export.
- Automated WCAG rule audits in Chromium, Firefox and WebKit; 320px reflow.
- Actual landing, generated workspace, decision ledger, Round 1 evidence and mobile screenshots.
- Manual visual review at desktop, tablet and mobile widths.

Automated tests do not establish a perfect design rating or independent accessibility conformance.


## Read-first refinement

Findings now read like a business document: each row has one readable claim, an explicit Edit action and a source link. A redundant quotation is omitted only when the visible claim exactly equals the source; edited or ambiguous findings retain their independent quotation. Wording changes are buffered until Apply wording is selected. Cancel or Escape discards the buffer and returns focus to the editing action. Regenerated reviews reset local editing state.

On narrow screens, a generated current review collapses the source form to a concise summary with an explicit Edit source / Collapse source action. The original source is never deleted. Source changes automatically keep the editor visible, and the evidence inspector remains available. Stale findings clearly show that counts belong to the previous review.

Acceptance now includes edit/cancel, keyboard focus recovery, mobile source expansion/collapse, existing export and accessibility checks. The design remains subject to visual and human usability review.


## Final document-composition pass

The source pane is read-first on desktop, tablet and mobile after a valid generation. A user explicitly enters source editing; source changes automatically keep the form available. Evidence inspection replaces the redundant preview of the same source and scrolls to the verified span, while retaining the other source. Section navigation is the authoritative count index; the review gate remains the overall blocker count. Removed the duplicate dashboard summary row rather than inventing metrics. Download format and print controls share one native keyboard-operable export disclosure; Copy brief remains directly available.

The landing uses an editorial serif display heading, system sans for application controls, and exact highlighted sample text to distinguish the product from a generic dashboard. The verification suite adds tablet and mobile export screenshots and audits the export disclosure and expanded source on all three browser engines. Existing original-source, editing, export, clarification, checkpoint, conflict-resolution and stale-output assertions are retained. Design sign-off still requires inspecting screenshots generated from this revision.


## Final spacing and density acceptance

Remove the repeated active-section count from the document heading (the review navigation already carries that count). The desktop source rail stretches to the content height so that the workspace is one coherent surface rather than a partial rail above blank canvas. The document body grows with its content instead of enforcing a 340px empty minimum after generation. On mobile, the seven review destinations use a two-column, four-row grid with at least 40px control height, independent of font wrapping. Empty client answers are a single explicit line rather than a separate heading and paragraph. The evidence reader remains scrollable and preserves exact original wording.

The browser suite asserts all seven destinations, a maximum 190px mobile navigation height at 390px, 320px reflow, and mobile export availability. All three browser engines additionally assert navigation target dimensions at 320px. This is a bounded final polish; no claim of universal aesthetic perfection or human-tested usability is made.
