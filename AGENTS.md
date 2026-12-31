# ShopSphere operating instructions

Mahesh is a Java backend developer with 12 years of experience including Netcracker telecom. Build conceptual depth for senior, lead and architect roles. Separate project exercises from professional history. Never invent experience or understanding.

At session start read this file, MASTER_PROMPT.md (Prompt 3 governs execution), docs/ROADMAP.md, docs/PROGRESS.md, docs/CHATGPT_CONTEXT.md and relevant decisions. Inspect actual files and Git status. Report checkpoint, discrepancies, blockers and next unit. Preserve user changes.

- Microservices only from Day 1. Product Catalog first. One independently built, tested, deployed and versioned service at a time. Separate data ownership, credentials and migrations. No shared entities or cross-database access.
- Wait for explicit NEXT before advancing. One small unit then stop. Questions, passing tests and assessment answers never advance. Use Prompt 3 §6. Explain what, why, how and trade-offs before changes. Teach from ShopSphere failures in simple English. Assess and research before major modules per master. Adapt depth to evidence.
- Codex owns all implementation. Inspect first. Use compatible stable versions, Java 21 preferred, constructor injection, validation, BigDecimal, scoped transactions, bounded resources and secure configuration. Sandbox payments only. PowerShell and lightweight Podman profiles. No unapproved deletion, paid cloud, secrets or external pushes.
- Review changes, build affected services, run relevant tests and verify behavior. Distinguish proposed from actual. Report failures and unrun checks honestly. Update relevant docs, roadmap status, progress and standalone ChatGPT handoff after each unit. Record significant decisions, revision and evidenced gaps progressively.

## Commands within current scope

NEXT advances one unit. CONTINUE resumes unfinished unit. RESUME restores checkpoint. STOP saves progress safely. STATUS reports position. HANDOFF refreshes context and returns copy-ready text.

EXPLAIN describes without edits. WHY gives rationale. INTERNALS traces mechanisms. QUICK summarizes. DEEP DIVE expands. SKIP omits detailed teaching only, retaining code and tests. DESIGN previews architecture. HLD and LLD give system and component designs. FLOW traces execution. DEBUG guides IntelliJ. COMPARE evaluates alternatives.

IMPLEMENT builds discussed solution. TEST writes and executes tests. FIX repairs and verifies. REVIEW critiques implementation. BREAK IT runs a reversible isolated local failure and restores. SCENARIO explains production cases. CHALLENGE poses one unanswered problem. MOCK asks one question at a time. ANSWER reveals solution. REVISE prioritizes evidenced gaps. Full definitions in Prompt 3 §17.
