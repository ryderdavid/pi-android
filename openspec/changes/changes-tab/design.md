# Design

## Context

The current build line retains only the last signed artifact per project; its field named shipped is not an install receipt. BuildWatch looks for work only in projects with that record. The bench already links tasks to issues and scans sessions incrementally, but specChats returns at most eight chats per open change. Neither can supply history alone.

## Goals / Non-Goals

Find a feature without recalling a chat or repository. Answer three separate questions: where is it, what needs me, and what keeps it open? Do not create another release queue, issue tracker, sign-off store or notification stream. No mandatory setup in unrelated repositories.

## Decisions

**D1. One line, not a dashboard.** Use design/boards/changes-tab, B revision 6. Keep Sessions first, Changes next, optional Feed; Tree via More on narrow screens with its existing direct entry and Back behavior. Local mode unchanged. Open defaults to all projects. Read the line from newest stage to earliest; a small Closed today shortcut goes to history, not a second listing. Show recent rows first within a stop, preserving queue order. Counts are changes, not tasks or builds. Hide empty stops in Needs you. Keep old inactive work (14 days) and finished-but-unclosed plans in expandable groups, never hiding an active request, running build or ready work. Reviewing a group can prepare a closeout request in its project chat; no automatic bulk close. Search by title, identifier, issue or build across the selected scope; history grouped by closure date.

**D2. Identify work independently of its chat.** The Mac enumerates configured Studio repositories, aliases and confined worktrees, not just chats or build projects. Normalize worktrees to repository identity. Index by repository + OpenSpec change identity, retaining its original identity through dated archive moves and distinguishing subsequent reuse. Prefer human titles over slugs. Reuse readWork/linkChange and build-work grouping; keep the epic as well as children. Ignore stale copies after archive. Associate code by explicit change or issue links and unambiguous Git evidence, not the last chat in a folder. Keep unmatched work visible by issue, branch or commit with unknown fields; coalesce once linked. Exclude docs-only commits from build readiness, not from planning.

**D3. Progress is evidence, not a percentage.** Compute one stage for the whole change and keep the events behind it.
- Planned: proposal, no implementation. In work: started, blocked, checking or still unmerged. Show task counts, branch delta and blockers; release-only tasks do not hold coding open. A partially released change stays in work with its shipped portion identified.
- On main: Git confirms the relevant work landed, including verified copied commits. Show ready, queued or building separately; don't mark Built until a verified artifact contains it. Failed builds return eligible work to ready with the reason. Keep missing-work warnings, ask, queue position and last build accessible. Reuse StudioBuilds and builds/send and ask; only eligible same-project ticks, no hidden selection. Explain that all of latest main goes along. Build authorizes signing, never installation.
- Built: label and commit, awaiting install. Installed: verified on required targets. For phone and daemon, show partial results separately. Skip only explicitly inapplicable steps (such as app builds for a direct rollout); missing integration is unknown, not inapplicable.
- Closed: required releases verified, sign-off complete if required, linked issues including epic closed, archive committed and pushed where applicable. Show exactly what remains, including contradictory tasks or missing evidence. A dropped checklist is not acceptance. Repairs reopen work on the same path with prior releases intact. Old archived records with incomplete proof remain searchable as unverified, not invented confirmations.

**D4. Keep release evidence.** Add a versioned, locked, persistent Mac release journal beside build-line.json. Record project, immutable release ID, actual commit, build label, relevant changes/parts, time, target and outcome. Deduplicate retries; retain superseded releases. Capture successful signing at finish before losing the parts; also map unticked work included by commit. Record phone install only from a verified install result for that artifact on the intended device, never a test install. Record daemon activation after successful switch, not dry-run or failure. Keep the latest known target state separate from historical installs, including rollback. Provide a documented common receipt format for other projects; do not modify their scripts here. Backfill only supportable facts from existing records, Git, archives and sign-offs. No guessed times or installs from tags or prose.

**D5. Needs you is a filter.** Join outstanding owner questions, explicit approvals and waiting sign-off items to their actual change via current work, explicit project/change and linked issue IDs. Use the active branch's sign-off state, not stale cards. A plan, a routine ready build, unread reply, failure or reported problem alone is not a request. Unknown associations stay in Sessions. Count each matching change once under current search/project constraints, before folding. Preserve the stop and show the action. On zero, show “Nothing needs you” and a return to Open. Track new request identities/revisions per Mac, independent of Feed. Opening a successfully refreshed Changes view acknowledges the dot for that snapshot only, not answers. Reissued requests light it again even at the same count.

**D6. Detail and return.** Same detail in a phone destination or second pane. Show actual times, versions, missing steps and requests. Link read-only proposal/design/tasks/specs, Beads list and individual issues, and all related sessions (including planning, handoffs, builds, archived and older than eight). Extend the existing incremental index with explicit handoff and release links; do not change bench limits. Page older results. Open in the correct workspace; if unavailable, say so and offer a new unsent draft with change context. Return restores filters, selection and position. Questions open the requesting chat. Use existing signoff.submit for the exact current item and chat, collect problem notes, leave unmarked items waiting. For multiple checks open the existing checklist. Never replay a stale action or infer closeout from a tap.

**D7. Cost and compatibility.** Add authenticated, paged list/detail reads under /api/v1 with stable IDs, revision, counts and source availability. Resolve only server-known IDs and confined regular documents, reject traversal/symlink escapes and bound reads. Reuse cached work and attention data for the dot; perform incremental bounded background refresh while watched. Lazy-load detail, closed history and chats. Keep Sessions responsive. Stale data is labeled and actions disabled; isolate errors by repository. New clients with old Macs show available legacy build data inside Changes and explain missing history; old clients keep the existing payload. Preserve older clients' behavior without two visible build surfaces on the new client.

## Component inventory

| Element | Existing components or theme |
| --- | --- |
| Tabs, dots, menu, search | PiTopBar, PiSeg dotIndices, PiMenu, PiTextField; share Sessions search field |
| Filters, stop headings and grouped rows | PiChip, PiType, PiCardGroup, PiIcon, PiTheme palette and spacing; reuse Feed filters and drawer rows |
| Stage line, task counts and path | Extend shared PiLineStop/piLineBelow for count, completed and future states; existing numbered queue stops lack completion. Share BenchBar rather than redraw it. |
| Build selection, notices and actions | PiTick, PiPrimaryButton, PiNotice, PiTactile; extract existing build controls |
| Documents, issues, chats and sign-off | PiSheet, PiIdTag, PiIcon, PiType, PiVerdictToggle; existing Markdown, session and checklist renderers |
| Split layout | PiWindowClass, PiTheme spacing and existing pane navigation |

## Risks / Trade-offs

- Historical coverage varies. Prefer an explicit gap over a false green check. Never treat a failed board read as zero issues.
- Older open proposals show-builds-in-line, send-ready-builds and find-finished-work assume the card, direct chat tap or unmerged readiness. This change supersedes that placement and interaction; latest-main rules win. Preserve Feed availability and its independent dot despite add-feed's old tab order. Reconcile any newly archived requirements before syncing, without editing unrelated plans.
- Roll out the daemon and app only after approval. Old clients can still use the line during rollout or rollback.
