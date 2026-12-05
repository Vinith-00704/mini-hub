# Gemini voice and six helpers: progress report (stopped for your testing)

Date: 2026-12-05. You asked me to stop within this phase so you can test what is done and review it. Everything is stopped; no agent is running.

Design: `docs/superpowers/specs/2026-12-05-gemini-voice-and-helpers-design.md`. Plan: `docs/superpowers/plans/2026-12-05-gemini-voice-and-helpers.md` (14 tasks).

## Where the work is

| # | Task | State |
|---|---|---|
| 1 | Encrypted store for the Gemini key, calendar link, voiceprint | Done, reviewed, committed |
| 2 | `voice` settings, Talk live shortcut, Gemini consent card | Done, reviewed (1 fix round), committed |
| 3 | Undo | Done, reviewed (1 fix round), committed |
| 4 | To-do list | Done, reviewed, committed |
| 5 | Calendar and meeting heads-up | Done, reviewed (2 fix rounds), committed |
| 6 | Focus mode and morning briefing | Done, reviewed (1 fix round), committed |
| 7 | Honest results (`Status:` on every Mini tool answer) | Done, reviewed (1 fix round), committed |
| 8 | To-do, calendar, focus and undo tools for Claude | Done, reviewed, committed |
| 9 | Undo, To-do, Focus, heads-up and briefing in the bot | Done, reviewed (1 fix round), committed |
| 10 | Gemini in the runtime: key, chat, router, live routes | Done, reviewed (1 fix round), committed |
| 11 | Voice ID: engine, installer, voiceprint store | Done, reviewed (1 fix round), committed |
| 12 | Talk live (real-time voice) in the bot | **Written and in your working folder, NOT committed and NOT signed off.** Four fix rounds on the voice check; the last review was stopped part-way |
| 13 | The Voice and Helpers pages in Customize | Not started |
| 14 | Docs, version 0.9.2, final review, your checklist | Not started |

Phases 5, 6 and 7 have not been started. They come after this job, as you said.

## What is committed, and what is not

- Plugin (`F:\claude mini-bot`): 11 local commits, **not pushed**. Plugin version is still **0.9.1** and runtime version 10. The version bump to 0.9.2 is part of Task 14.
- Hub (`F:\mini-hub`): 3 local commits (design, plan, rules), **not pushed**; plus this report.
- Task 12 sits as uncommitted files in `F:\claude mini-bot\runtime\overlay\` (`GeminiLive.cs`, `AudioOut.cs`, `TalkLive.cs`, `AppTalkLive.cs`, and edits to `App.cs`, `LiveVoice.cs`, `Dictation.cs`, `Api.cs`, `AppHelpers.cs`, and the runtime's `activity.mjs`, `visibility.mjs`, `runtime.mjs`). I did not commit it because it has not passed review.
- Nothing is installed on your PC or phone from this work. Your own Mini is untouched (it has been off since Nov 30). Nothing was sent to Google: there is no Gemini key anywhere yet.
- The Glyph kit file is in `F:\mini-hub\android\app\libs\` and git ignores it.

## What you can test now, and how

All of this needs the new code running, which is not installed (see "How to test" below). Each item says what you should see.

1. **Undo.** Right-click Mini > Undo. After a change of look, it names the change and puts it back. After changing something about permissions or computer control it says "Undo: can't undo the last change" and, when clicked, tells you why. It never reverts a bot that has changed since.
2. **To-do.** Right-click > To-do opens a window: add (Enter), a due time such as "in 20 minutes" or "17:30", tick, delete. A due item shows once at its time. Finished items are removed after 7 days. This window is hidden from every screen capture, including your own Snipping Tool, so that to-do text can never reach Claude through a screenshot.
3. **Focus.** Right-click > Focus: 25 / 50 / 90 minutes / until I stop. A small "focus" badge with the time left appears. Roaming, reactions and spoken replies stop; permission and computer-control questions still come through. At the end it says how many things were held.
4. **Honest results.** In a Mini Claude session, tool answers start with `Status: done`, `not checked`, `failed`, `waiting for you` or `refused`. A click that ran says `not checked`, and a question still open says `waiting for you`.
5. **Claude tools** (only in Mini's own session): to-do add/list/done, today's calendar, focus start/stop, undo.
6. **Briefing and heads-up settings** exist as `/mini-bot set` fields (briefing days, time, say-aloud; heads-up minutes). The briefing is built locally and sent nowhere.

## What cannot be tested until Task 13

Task 13 builds the pages where you type the Gemini key and the calendar link, press Learn my voice, and switch Quick chat on. Without it there is no box for the key or the link, so these cannot yet be used end to end: Quick chat by Gemini, Talk live, voice ID enrolment, the calendar link, and therefore the heads-up and the calendar in the briefing.

## Decisions and limits you should know about (all fail on the safe side)

- **Nothing reaches Google unless you turn it on.** Typed chat goes to Gemini only with Quick chat on and your consent; a message starting with "Claude," never goes, nor does one with an attachment or starting with "/", nor one while Claude is working or has answered in the last 5 minutes. Claude's answers, your to-dos, calendar and voiceprint never go to Google.
- **Quick chat needs Mini's own Claude session switched on.** With it off, typed messages are refused with "Switch on my Claude session so I can hand things over", and stay in your box.
- **Ephemeral tokens are unproven on a free key.** The code asks Google for a short-lived voice token first and falls back to using the key itself for one talk. Your first real Talk live will show which one happened.
- **Image generation is not built.** The free key has none and you do not want to pay.
- **Voice ID is a lock on the door, not a vault.** A recording or AI clone of your voice could fool it, and a stranger quieter than the bot's attention level, or speaking inside your own loud speech, may not be noticed. It only narrows what is allowed; it never skips a permission question.
- **Voice ID refuses you more than you might like.** To stay safe it refuses on doubt: a cough or breath in the window, a steady TV or fan starting mid-talk, or two tool requests in one go. Refusals often come in twos. Toggle Talk live off and on after the noise stops, or use headphones. The numbers (0.60 to count as you, 0.75 to learn from, 0.40 as "someone else") come from synthetic voices, so you will tune them after enrolling your real voice.
- **Only you can switch voice ID off or forget your voiceprint**, by your own click in the bot. Nothing with just the runtime token can.
- **Voice ID installs once**, with `/mini-bot speech install voiceid` (about 30 MB, files checked by fixed hashes, official sherpa-onnx downloads).
- **Informational cards (heads-up, briefing) wait behind questions**, so they can never delay a permission prompt.
- **The 7-day removal of ticked-off to-dos** was my addition, so finished items cannot lock the 200-item limit.

## Known open items (small, recorded for the final review)

About 80 minor findings from the reviews are listed in `.superpowers/sdd/2026-12-05-gemini-voice-and-helpers/*-review.md`. The ones worth a look: invisible characters between "Claude" and the comma can still send a message to Gemini (a one-line fix pending); a refused undo uses up that entry; the heads-up's "starts in N minutes" can go stale while its card stays up; a late transcript word can take up to 1.5 s.

## How to test

Your real Mini reads the plugin installed from GitHub (still 0.9.1), so local commits are invisible to it. Two ways, your choice:

1. **Practice copy (recommended).** I run the new code from `F:\claude mini-bot` against a throwaway data folder, so your real bot and settings are untouched, and you try the items above on screen.
2. **Push and update.** You push the plugin; I first set the version to 0.9.2 so `claude plugin update` finds it. Mini then runs the new code for real.

## What I do next, in order, when you say go

1. Finish the Task 12 review (voice check, fourth round) and commit it if it passes.
2. Task 13: the Voice and Helpers pages.
3. Task 14: docs, version 0.9.2, a final whole-job review, the renumbering of the later phases, and your complete testing checklist.
4. Then Phases 5, 6 and 7.
