# Sprint 3 Usability and Accessibility Test Protocol

**Version:** Draft 0.1, 2026-12-02 (category A preparation: protocol only)
- No session has been run.
- No participant has been contacted.
- No result is recorded.

**Owner (suggested):** Ahmet (`ahmetserdar41`), QA. Azra (`azrayy`) coordinates participants and UI fixes. Assignment pending Mert's confirmation.

**Related Issues:**
- [#67](https://github.com/mert494/student-information-system/issues/67) (S3-16);
- depends on [#52](https://github.com/mert494/student-information-system/issues/52) (S3-01 scope), S3-10/11/12 (built UI) and S3-14 (runtime).

**Status:** Draft for review.
- Nurefşan accepts the protocol, task wording and success criteria (category C).
- Arda reviews feasibility and the tooling (category D).
- Values marked **Proposed** are not approved.

## 1. Purpose and sources

This protocol says how the built Sprint 3 user interface will be tested with real users (NFR-USE-01) and checked for accessibility (NFR-ACCESS-01 (b)), and how the results will be recorded.

| Source | Used for |
| --- | --- |
| [NFR and Quality Measures Draft 0.8.4](https://github.com/mert494/student-information-system/blob/409049b69f25596968ae2ba678abd2afbfdd798e/docs/sprint2/NFR_Quality_Measures.md) | NFR-USE-01, NFR-USE-02, NFR-ACCESS-01 (a)/(b), NFR-PRIV-01 and their measurement methods |
| [Product Owner decision, 2026-11-22](https://github.com/mert494/student-information-system/pull/45#issuecomment-7084805589) | WCAG 2.2 AA target; at least 5 testers per core flow before final acceptance |
| [Product Owner MVP scope proposal, 2026-11-29](https://github.com/mert494/student-information-system/issues/52#issuecomment-7259777231) | P1 (FR-01–FR-05) and P2 (FR-06/07 as one workflow) |
| [Sprint 3 Test Strategy, PR #68](https://github.com/mert494/student-information-system/pull/68) | Accessibility test plan (§11) and cases T-UI-01…07 |
| [PR #44 review 6029857255](https://github.com/mert494/student-information-system/pull/44#pullrequestreview-6029857255) | Items carried over from the Sprint 2 prototype check |

## 2. What is decided and what is not

| Item | Status | Owner |
| --- | --- | --- |
| WCAG 2.2 Level AA as the accessibility target | **Decided** (PO, 2026-11-22) | Nurefşan |
| At least 5 testers per core flow | **Decided** (PO, 2026-11-22) | Nurefşan |
| The four core flows (§4) | From NFR-USE-01; FR-06/07 flows depend on the MVP scope decision | Nurefşan |
| ≥80% task success per flow | **Proposed** | Nurefşan to accept |
| Enrollment in ≤4 steps from the home screen | **Proposed** | Nurefşan to accept |
| Targets apply to the built UI only, or also to the remaining prototype items | **Open** | Nurefşan |
| Automated accessibility tool | **Proposed:** axe DevTools / axe-core 4.10.x in the browser; CI placement depends on G1 | Arda |
| Screen reader | **Proposed:** NVDA (latest) + Chrome on Windows, as in NFR-ACCESS-01 (b) | Arda (feasibility) |

## 3. Roles

| Role | Person | Duty |
| --- | --- | --- |
| Facilitator | Ahmet | Runs the session and reads the script. Gives no hints beyond the allowed prompts (§6). |
| Observer / note-taker | A second team member, if available | Records steps, errors and time on the record sheet (§8) |
| Participant coordinator | Azra | Finds participants and books times |
| Fix owner | Azra (UI), the slice author (logic) | Fixes defects; Ahmet rechecks them |
| Acceptance | Nurefşan | Accepts results or decides on gaps |

A team member who built the screen under test is not a participant for that flow.

## 4. Core flows and task scripts

Every task starts from a fresh login with a synthetic account (§5). Participants read the instruction on a card; the facilitator does not explain the UI.

### Flow A — Student: enroll in a course offering (FR-05, P1)

| Field | Content |
| --- | --- |
| Start state | Logged in as an Active synthetic student on the home screen. At least one open offering with free seats exists. The student is not yet enrolled in it. |
| Task card | "You want to take *DEMO 202 Software Engineering* this term. Register for it." |
| Success | The registration appears in the student's own registration list. Exactly one registration exists in the database. |
| Steps counted | Every click, selection or submit from the home screen to the confirmation. Back or cancel actions count as steps. |
| Watch for | Finding the offering; telling Course apart from CourseOffering; understanding the confirmation |
| Optional error task | The same student tries again. Pass if the duplicate message is understood without help (NFR-USE-02). |

### Flow B — Student: view published grades (FR-07, P2)

| Field | Content |
| --- | --- |
| Start state | Logged in as a synthetic student with at least one published and one unpublished grade |
| Task card | "Find your grade for *DEMO 101*." |
| Success | The participant states the correct published grade. The unpublished grade is not shown. |
| Watch for | Navigation to grades; reading the grade correctly; any confusion about missing (unpublished) grades |

### Flow C — Instructor: enter a grade (FR-06, P2)

| Field | Content |
| --- | --- |
| Start state | Logged in as the synthetic instructor assigned to the offering. One enrolled student has no grade yet. |
| Task card | "Enter the grade [value within the approved scale, OQ-07] for student *Synthetic Student A* in *DEMO 101*." |
| Success | The grade is saved for the correct registration and shown as saved. |
| Watch for | Finding the correct student row; the input label; the validation message for an invalid value |

### Flow D — Staff: create a student (FR-03, P1)

| Field | Content |
| --- | --- |
| Start state | Logged in as a synthetic Student Affairs Staff user on the home screen |
| Task card | "A new student has joined. Add them to the system: [synthetic name, student number, e-mail on the card]." |
| Success | The student appears in the student list with the entered values. Required-field errors, if any, were understood and corrected without help. |
| Watch for | Field labels; required-field indication; error messages that name the field (NFR-USE-02) |

**If FR-06/07 are deferred:**
- Flows B and C are marked **Deferred**, not failed. NFR-USE-01 is then judged on Flows A and D only.
- This needs the Product Owner's explicit decision (§2, "Open").

## 5. Participants and data

- **Number:** at least 5 per flow. One person may do several flows, but each flow needs 5 people who have not seen that screen before.
- **Who:** students outside our team who have not used or built the system.
  - No real student account or real personal data is used.
  - Participation is voluntary, and a participant can stop at any time.
- **Consent:** before starting, read a short verbal statement:
  - it is the system being tested, not the person;
  - no name is recorded;
  - notes are kept only as anonymous IDs.
- **Anonymity (NFR-PRIV-01):** participants are recorded as `P01`, `P02`, …
  - No name, student number, e-mail, face, voice or screen recording with personal content is stored.
  - No identity list is kept in the repository.
- **Accounts and data:** synthetic only. Examples: Student `synthetic-student-a`, course `DEMO 101`. The seed comes from S3-04 (#55).
- **Recruitment:** Azra books the participants. Recruiting someone is not the same as testing them: only completed sessions count (#67).

## 6. Session procedure (about 15–20 minutes per participant)

1. **Prepare (before the participant arrives):**
   - Reset the demo database to the synthetic seed.
   - Note the UI commit SHA, backend SHA, browser and version.
   - Open the login page.
2. **Introduction (2 minutes):** read the consent statement (§5). Ask the participant to think aloud.
3. **Tasks:**
   - Give one task card at a time.
   - Start timing when the card is read.
   - Stop timing at success, when the participant gives up, or at a 5-minute limit.
4. **Allowed prompts only:**
   - "What would you do next?"
   - "What are you looking for?"
   - "Please continue as you think best."
   - Any other help counts as **assisted** and the task is recorded as not successful without help.
5. **After each task:** ask one question, "How easy or hard was that, from 1 (very hard) to 7 (very easy)?". This is a single-ease question, recorded for information only, not as a target.
6. **Close:** ask "Was anything confusing?" and thank the participant. Reset the data before the next session.

## 7. Measures

| Measure | Definition | Target |
| --- | --- | --- |
| Task success without help | Success condition met with no help beyond the allowed prompts | ≥80% per flow (**Proposed**) |
| Steps (Flow A) | Counted as defined in §4 Flow A | ≤4 (**Proposed**) |
| Steps (Flows B–D) | Same counting | For information only |
| Errors | Wrong path, wrong value, or an error message shown | For information; each one is analysed |
| Time on task | Seconds from reading the card to the end | For information only |
| Ease rating | 1–7 single-ease question | For information only |

**Judgement (from NFR-USE-01):**
- Each flow is judged separately.
- Flow A passes only if both its success and step targets hold. Flows B, C and D pass on the success rate.
- A flow with fewer than 5 completed sessions is **Pending**.
- NFR-USE-01 passes only if every in-scope flow passes.

## 8. Record sheet (one row per participant and task)

| Date | UI SHA | Participant | Flow | Success (Y / N / Assisted) | Steps | Errors (count and short note) | Time (s) | Ease (1–7) | Observation |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| [TODO] | [TODO] | P01 | A | [TODO] | [TODO] | [TODO] | [TODO] | [TODO] | [TODO] |

Records are kept in a sheet in the repository (`docs/sprint3/`) or attached to #67, with anonymous IDs only. Rows are added only for sessions that actually took place.

## 9. Built-UI accessibility checks (NFR-ACCESS-01 (b))

These run on the same UI commit as the sessions, on every core-flow screen and in every state: loading, empty, error, unauthorized and validation error.

| # | Check | Method | Pass condition |
| --- | --- | --- | --- |
| AX-01 | Automated scan | axe in the browser, WCAG 2.0/2.1/2.2 A and AA tags | 0 violations; "needs review" items checked manually |
| AX-02 | Keyboard only | Tab, Shift+Tab, Enter, Space, Esc; no mouse | Every control reachable and usable; logical order; no keyboard trap |
| AX-03 | Visible focus | Look at each focused element | Focus is always visible, ≥3:1 against its background, and not hidden by other content (2.4.11) |
| AX-04 | Screen reader | NVDA + Chrome | Page title, headings, labels and list sizes are read; state changes and errors are announced |
| AX-05 | Labels and errors | Inspect forms | Every field has a visible label; an error names the field and the fix (3.3.1, 3.3.3) |
| AX-06 | Contrast | Computed from CSS or measured | Text ≥4.5:1 (large text ≥3:1); controls and focus ≥3:1 |
| AX-07 | Reflow and zoom | 320 CSS px width; zoom 200% and 400% | No horizontal scrolling at 320 px; no clipped text |
| AX-08 | Not colour alone | Inspect statuses and errors | Meaning is also given in text or by an icon with text |
| AX-09 | Target size | Measure buttons and links | At least 24×24 CSS px, or enough spacing (2.5.8) |
| AX-10 | Remaining criteria | Manual review against the WCAG 2.2 A/AA list | Each criterion recorded as Pass, Fail or Not applicable, with a reason |

**Claims:**
- A pass on AX-01 alone is never reported as WCAG conformance.
- Only AX-01 to AX-10 together, with no failure, can support a conformance statement for the screens tested.

## 10. Carried over from the Sprint 2 prototype

Checked first on the built UI:
- focus order matching the screens;
- inactive-student enrollment message (409, clear text; PO decision of 2026-11-23);
- grade-entry column headers as visible labels.

## 11. Defects, fixes and rechecks

| Severity | Meaning |
| --- | --- |
| Blocker | A participant cannot complete the task, or an A/AA criterion fails on a core flow |
| Major | The task is completed only with difficulty or with an error, by 2 or more participants |
| Minor | Small confusion or a cosmetic issue |

- Each defect records the UI SHA, flow, screen, steps, the WCAG criterion if any, and the severity.
- It is reported to Azra or the slice author.
- After the fix, the affected check is repeated on the new SHA. The result is recorded with both SHAs.
- A flow's success rate is not recalculated by removing sessions. A changed UI needs new sessions if the change affects the task.

## 12. Timeline (proposal)

| When | What |
| --- | --- |
| Now | Protocol review (Nurefşan, Arda, Azra) |
| Built UI for a flow is merged and the demo environment runs | AX-01…AX-10 on that flow; first fixes |
| After the accessibility fixes | Usability sessions, ≥5 per flow |
| Before the release candidate | Rechecks; results and gaps sent to Nurefşan for disposition |

- **Risk:** if the built UI arrives only in the last days before 14 December, there may not be enough time for 5 sessions per flow and a recheck.
- In that case the flow is reported as **Pending** with its reason; results are not estimated.

## 13. Boundaries

- This is a protocol. No session, accessibility check or participant contact has happened.
- The local axe check of PR #70 recorded in the test strategy is a component check, not a result of this protocol.
- The Proposed targets and the Open items in §2 are not decided by this document.
