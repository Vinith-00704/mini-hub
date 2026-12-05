# Gemini voice and six helpers: report for the owner

Date: 2026-12-05. Plugin 0.9.2, runtime version 10, settings version 6. Design: `docs/superpowers/specs/2026-12-05-gemini-voice-and-helpers-design.md`. Plan: `docs/superpowers/plans/2026-12-05-gemini-voice-and-helpers.md`.

This replaces the earlier progress report, which is out of date (it says plugin 0.9.1, Task 12 uncommitted and nothing pushed).

Short version: everything in the plan is built and committed locally. The plugin up to the key-from-`.env` commit was pushed by you and installed on this PC (plugin 0.9.2, runtime restarted on version 10). Task 13 (the Voice and Helpers pages) and this task's docs are local commits that are not pushed yet. **No real Gemini call was ever made and the real microphone was never used by any test.** Your hand test is the first real run of all the voice parts.

## What was built

All in the plugin repository (`F:\claude mini-bot`) unless it says hub. Every commit is local; the first twelve were reviewed by a separate reviewer, with fix rounds where it found real problems.

| # | What | Plugin commit |
|---|---|---|
| 1 | Encrypted store for the Gemini key, the calendar link and the voiceprint; the rules for "Gemini for talking only" (hub docs 03 and 09, `AGENTS.md`) | `ca6b7b7` (hub `74b6dd8`) |
| 2 | The `voice` settings, the Talk live shortcut (off by default), the Gemini consent card, runtime version 10 | `6fbfbfb` |
| 3 | Undo for Mini's own changes | `fd009c6` |
| 4 | To-do list | `904dd15` |
| 5 | Calendar (private iCal link) and meeting heads-up | `6f27d76` |
| 6 | Focus mode and the morning briefing | `93e487b` |
| 7 | Honest results: a `Status:` line on every Mini tool answer | `2f07f1d` |
| 8 | The seven tools for Claude: `todo_add`, `todo_list`, `todo_done`, `calendar_today`, `focus_start`, `focus_stop`, `mini_undo` | `2f069b4` |
| 9 | Undo, To-do, Focus, heads-up and briefing in the bot | `8a917ae` |
| 10 | Gemini in the runtime: key, chat, the router (who answers), the live routes | `a4489b5` |
| 11 | Voice ID: engine, installer, voiceprint store | `1276bf3` |
| 12 | Talk live: real-time voice with Gemini in the bot | `7cdc2ce` |
| - | The Gemini key from a `.env` file (your request), plugin version 0.9.2 | `e780eba` |
| 13 | The Voice and Helpers pages in Customize | `41078b3` |
| 14 | This report, the README, the docs and the renumbering of later phases | not committed yet (the controller commits it) |

Hub repository (`F:\mini-hub`, docs only): `75996ad` design, `45b2193` plan, `74b6dd8` rules, `d618e76` the earlier progress report. Task 14's doc changes are not committed yet.

Note on `7cdc2ce`: its commit message says one voice-check gap in the first second is still open. That is out of date. The code that closes it was already in that commit, and a later scoped review (`task-12-rereview-r5.md`) found the gap closed: sound in the first second no longer raises the thresholds, and a quiet stranger or TV in the first seconds is now noticed (540 trials, 0 missed, against 19 missed with the earlier code).

## Where things are

- **Right-click the bot:** **Undo "…"** (takes back the last change to Mini), **To-do**, **Focus** (25, 50, 90 minutes or until you stop it), **Talk live**.
- **Customize > Voice:** the key's status, **Check**, **Remove**, **Open the .env file**, Quick chat by Gemini, I use headphones, the Talk live shortcut (shown; change it with `/mini-bot set talk-live-key`), Voice ID with Learn my voice, Reset to my first recording, Forget my voice, and "What goes where".
- **Customize > Helpers:** the calendar link (a hidden box that clears once sent), minutes before a meeting for the heads-up and whether it is said aloud, the morning briefing's days, time and whether it is said aloud, the default length of a focus.
- **Claude Code:** `/mini-bot speech install voiceid` installs voice ID. `/mini-bot set` also has `quick-chat` and `headphones` (it can switch them off; switching them on is only your click in Customize > Voice), `talk-live-key`, `heads-up-minutes`, `heads-up-say`, `briefing-days`, `briefing-time` and `focus-minutes`.
- **Your key:** `%APPDATA%\ClaudeMiniBot\.env`, the line `GEMINI_API_KEY=`.
- **The six helpers** are only in Mini's own session, on the PC. Nothing in this job reaches the phone app or Mini Hub.

## Decisions taken (R1 to R27)

1. **R1:** removing a routine is also recorded for undo, not only settings changes.
2. **R2:** a heads-up and the briefing are cards with buttons (Join, OK, Dismiss), not plain announcement text, and wait up to 10 minutes.
3. **R3:** while focus is on, heads-ups, the briefing, to-do reminders, idle reactions, notices and spoken replies are held; permission, trust and computer-control questions never are. At the end Mini says "N things were held".
4. **R4:** the outcome of a tool (`Status:`) travels from the tool to the bot's activity report without changing the code's shape.
5. **R5:** runtime version 10 was raised early (Task 2), so the new tools worked during the build.
6. **R6:** the router asks "is there a voiceprint?" through the secret store, so the router did not have to wait for voice ID.
7. **R7:** the voice ID install option lives in the `/mini-bot speech install` handler and `install.ps1`; the other `commands.mjs` is untouched.
8. **R8:** the overlay fetches the voiceprint with a POST route that only the bot's window may call.
9. **R9:** Learn my voice needs the existing microphone consent and shows the red mark while each sentence records; no audio is kept after the voiceprint sample is made.
10. **R10:** the Gemini or Claude label appears on a reply only when the runtime sends it (an older runtime shows none).
11. **R11:** your rule "I'll test it manually, no new test suites" outranks the reviewers' test checks.
12. **R12:** the work was done in your own repositories with local commits only, as you allowed.
13. **R13:** a change to something undo may never loosen leaves a marker in the undo list, so "undo" cannot silently revert an older item; clicking it says "I can't undo changes to permissions, computer control or listening." and lets go of the marker.
14. **R14:** the settings `live.review` and `notifications.onAccessChange` count as safety switches: undo never takes them back.
15. **R15:** ticked-off to-dos are removed after 7 days, so finished items cannot fill the 200-item limit (Gemini has no remove tool).
16. **R16:** informational cards (heads-up, briefing) never delay a question that needs your answer; they wait behind it and are not lost.
17. **R17:** a computer-control click that ran is `not checked`, not `done`: a click that ran says nothing about whether it did what you wanted.
18. **R18:** the failed or waiting tag stays next to the final reply and clears when you send a new prompt.
19. **R19:** the Undo menu row stays clickable when the newest entry is a marker, so you can reach older changes.
20. **R20:** forgetting the voiceprint needs your own click in the bot, because it turns the speaker check off for everyone.
21. **R21:** switching voice ID off needs your own click in the bot; switching it on does not.
22. **R22 and R23:** the voice check scores each stretch of speech on its own, from all audio since the last decision; anything unscored, late or cut off counts as "not sure"; two tool calls for one request cannot use different verdicts.
23. **R24:** a steady noise that starts mid-talk at level 6 or more (a TV, a fan) refuses every request until it stops or you switch Talk live off and on.
24. **R25:** refusals come in twos (a late word of a refused request is held back), and a click or a cough between two requests refuses the next one. A time limit on that is a decision for after your test.
25. **R26:** the key is given through a `.env` file in the data folder, which Mini imports, encrypts and empties.
26. **R27:** the Voice page has no key box; it shows the key's status, Check, Remove and a button that opens the `.env`. The calendar link box stays.

Also: the To-do window and the focus badge are hidden from every screen capture (including your own Snipping Tool, recordings and screen sharing), so to-do text can never reach Claude in a picture. Quick chat refuses everything while Mini's own session is off ("Switch on my Claude session so I can hand things over"), and your text stays in the box.

## Voice ID: the engine and the model

Voice ID runs in the bot, on this PC, through sherpa-onnx's C API loaded from the bot's compiled code. It is installed once, by `/mini-bot speech install voiceid` (`runtime/speech/install.ps1`, about 30 MB). Everything is downloaded and checked first; a file that does not match is deleted and nothing is installed. The pinned SHA-256 values, copied from the installer:

| What | Source | SHA-256 |
|---|---|---|
| sherpa-onnx v2.0.3 Windows x64 library archive (`sherpa-onnx-v2.0.3-win-x64-shared-MT-Release-no-tts-lib.tar.bz2`) | github.com/k2-fsa/sherpa-onnx | `06bfa330d96cba1963fc7f43df1049db785e0662724a15ff8eb8467d3086db16` |
| `sherpa-onnx-c-api.dll` (kept from the archive) | the archive | `8c1dcee0f9a43defa55c3f7792f664d2766259da097ca47783c161825b5f6b04` |
| `onnxruntime.dll` (kept from the archive) | the archive | `7f66f939a881baf4f46a2216496798edf4a1429878b646d12674aa62f27d8a25` |
| CAM++ English speaker model (`3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx`) | the same project's speaker-recognition release | `98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5` |

Why: in a spike before the build, the C API worked under the bot's own compiler, loaded in about half a second and made a voiceprint from 3 seconds of audio in about 26 ms. The model gives 512 numbers per voice. The reviewer matched the archive and model hashes to GitHub's own and the structure layout to the v2.0.3 header file.

**The thresholds come from synthetic voices.** Two built-in Windows voices scored 0.81 to 0.92 against themselves and 0.21 to 0.39 against each other. So: 0.60 and above counts as you, 0.75 and above is confident enough to learn from, below 0.40 is clearly someone else; in between is "not sure". These are kept in one place and you tune them after enrolling your real voice. Whisper's own files (whisper.cpp b5454 and the English "base" model) are as before.

## The Gemini models

**These are not verified.** Mini does not have a fixed model name: when you press **Check**, it asks Google which models your key can use and picks by name: a Flash chat model (newest stable first, then Flash-Lite) and a Live model (one that offers the live "bidi" method, or with "live" or "native-audio" in its name). It tries the chat model once with a fixed two-word question. All of that was only run against a throwaway fake Gemini on this PC. **No real Gemini call was ever made, by anyone, in this job.** Whatever Google calls its models today, your first Check shows what Mini found, and the line in the bot after you save the key says whether your key can do live voice.

## Limits and costs that fail on the safe side

- **R24 and R25.** After a steady noise starts mid-talk, requests are refused until it stops or you toggle Talk live off and on. Refusals often come in twos. A click or cough between two requests refuses the next one. Use headphones or a closer microphone.
- **The first second.** Right after Talk live starts, Mini listens to the room for a second and sends nothing. If it hears sound in that second (a click, a cough, a TV, your own first word) it waits up to 5 seconds, and the first request after is refused. Speak after the red mark appears, then repeat a refused first request.
- **Steady noise at the start.** If you start a long sentence as it switches on, in a room with a steady noise at level 6 or more, every request is refused for the rest of that talk until you switch it off and on again, and nothing says why.
- **Sound that never changes.** A TV that holds one exact level for a whole second (within about 10 percent) is taken as the room, and its words in your pauses can pass unnoticed as yours. A real TV or a person varies far more than that.
- **Steady rooms for the old "Hey Mini" path.** It answers "couldn't tell" in a steady room above about level 14.
- **A short tail.** Mini refuses requests that include the last 0.3 seconds of a cut-off sentence; about 2 in 100 of your own sentences may be refused for that reason on synthetic voices.
- **The recording on the Voice page.** Each Learn my voice sentence stops by itself after 20 seconds, 15 seconds of recorded audio, a lock or sleep of the PC, or the red mark's Stop. A sentence with 8 seconds of near-silence is given up.
- **Quick chat.** Needs Mini's own session on, and then only while Claude is not working and has not answered in the last 5 minutes. Two Gemini replies within a second may show only the later one.
- **Voice ID is a lock on the door, not a vault.** A recording or an AI copy of your voice could fool it; a cold or a noisy room can make it miss you. It only narrows what is allowed and never skips a permission question.
- **Voice ID on the quiet side.** A stranger quieter than the bot's attention level, or speaking inside your own loud speech, may not be noticed.
- **Only you can switch it off or forget your voice,** by your own click in the bot. Nothing holding only the runtime's token can.
- **Free tier.** Google may use what it receives to improve its products; Mini says so on the consent cards. Free-tier quotas can run out: Mini says so once and typed messages go to Claude; Talk live switches off with the reason shown.

## What is NOT verified

Be clear that these have only been read, or run against fakes:

- **A real microphone.** Nothing in the job used one: not Talk live, not Learn my voice, not the "Hey Mini" voice check, not the half-duplex rule while Windows reads an answer.
- **A real Gemini.** No call to Google at all. In particular: whether **ephemeral tokens work on a free key**, and whether Google wants the token as `?access_token=` in the address (what the code does, from Google's own guide) or as an `Authorization` header (a two-line change). If Talk live is refused when you first try it, tell me. If the key cannot make a token, the bot falls back to holding the key in memory for that one talk; the bot does not show on screen which of the two it used, so the practical test is that Talk live connects.
- **The bot on screen.** The menu rows, the To-do window, the focus badge, the cards, the live ring, the tray text, and the two new Customize pages were drawn from the compiled code into pictures, not clicked and watched.
- **The voice ID installer on this PC.** The hashes were checked against GitHub's, and the scratch run used the real models, but `/mini-bot speech install voiceid` has not been run on your PC.
- **Learn my voice with a real voice**, and the voice check's thresholds with a real voice.
- **The new tools in a live Mini session.** Their registration in the mod loader and the version message of an older Mini were not seen in a real Claude session.
- **The phone with plugin 0.9.2.** Nothing from this job is for the phone. The phone's copy of the plugin is 0.9.0; Update Mini Bot there would fetch 0.9.2, which has not been tried in Termux.
- Reconnect, going away, idle and stale paths in Talk live (read, not run), a calendar link from a real calendar, a crash of the bot while Talk live shows, and Windows' lock or sleep during a recording.
- The `.env` import against your real data folder: it was run on a practice folder with a fake Gemini. The template file exists in your data folder, and no key has been put in it.

## Known small problems

About 80 small findings from the reviews are in `.superpowers/sdd/2026-12-05-gemini-voice-and-helpers/*-review.md`. The ones worth knowing:

- A message with an invisible character between "Claude" and the comma (or a Cyrillic look-alike letter) can still be sent to Gemini instead of straight to Claude (a one-line fix, not yet made).
- A refused undo uses up its entry, so a second "undo" goes to the next older change.
- A heads-up card says "starts in N minutes" and the number does not update while the card stays up.
- Two cards at the same moment (for example two heads-ups): the second may be dropped by the cards queue's existing time-out.
- A to-do reminder and a routine due in the same 15 seconds share one announcement slot; the routine's words can be lost.
- A late spoken word can take up to 1.5 seconds to count.
- A crashed bot can leave the Talk live indicator showing until restart (the safe direction).
- The focus badge hides while the live ring shows.
- The briefing can lose a day if the very first calendar read fails in the last seconds of its morning window.

## What you need to do by hand

**For the phone: nothing from this job.** The app (0.5.2, versionCode 7) is already installed; Gemini, voice ID and the helpers are PC only. The phone's plugin copy is 0.9.0. "Update Mini Bot" in the app would fetch 0.9.2 (untested in Termux); that is your call and nothing needs it.

**For the PC:** this PC already runs plugin 0.9.2 and runtime 10 (the 0.9.2 you pushed, up to the `.env` commit). The Voice and Helpers pages (Task 13) and the docs are local only until you push; after that, update with `claude plugin marketplace update claude-mini-bot` and `claude plugin update mini-bot`, then `/mini-bot stop` and `/mini-bot start`. Nothing in this job pushes for you.

## Your checklist

Use your own key and your own calendar. Each step says what you should see. If a step shows something different, stop and tell me which step.

1. **Key.** Open `%APPDATA%\ClaudeMiniBot\.env` (Customize > Voice > Open the .env file) and paste your key after `GEMINI_API_KEY=`. Save. Within about 15 seconds the bot says the key is stored (and either "Open my menu > Talk live to talk to me." or "your key can't do live voice"), and the line in the file is empty again, with a short comment that says when the key was imported.
2. **Check.** Customize > Voice > **Check**. It lists a chat model and a live voice model, or says "Your key can't do live voice". The page says a key is stored, never the key.
3. **Quick chat.** Switch **Quick chat by Gemini** on. A card asks you, in plain words, about sending what you type to Google. Say yes (your own click). Quick chat now shows on.
4. **Small talk and a real request.** Type "hello, how are you?": it is answered quickly and the reply has a **Gemini** label. Type "open my downloads folder" (or something real): the reply label says **Claude**, and Claude works as usual, asking where it always asks. A message that starts with "Claude," goes straight to Claude.
5. **Voice ID.** In Claude Code run `/mini-bot speech install voiceid`. It asks, downloads about 30 MB and says it is installed. Then Customize > Voice > **Learn my voice**: it asks about the microphone if needed, then five short sentences; the red microphone mark shows while each one records, and the page says when it is done. Check that the page shows your recording and when it last learned.
6. **Talk live.** Right-click the bot > **Talk live** (or your shortcut). The first time a card asks about streaming your voice to Google; say yes. Then: the red microphone mark shows, the bot has a live ring, the tray icon says "Talk live is on". Wait a second for the red mark, then talk. Gemini should answer within about a second, and your words and its words appear in the bubble. Interrupt it (with headphones on, and "I use headphones" switched on). Ask for something real ("open my downloads folder"): Gemini says it passed it to Claude, Claude does it, and the answer is read by the Windows voice, not Gemini's. Switch Talk live off: the mark and the ring go. **The indicator should show the whole time, even if you hide the bot.** Say "stop talking" once to check that ends it too.
7. **Which token.** The bot does not show which kind of token came back. Only whether Talk live connected. If it did not connect, or ended at once with a message about the key or the token being refused, tell me; that is the one place I might need to change two lines. (The code sends a short-lived token as `?access_token=`, or falls back to holding your key for that one talk.)
8. **Someone else.** With voice ID taught and Talk live on, have another person ask for something real ("open my downloads folder"). Mini says only the owner can ask that, and nothing happens. Chat (small talk) still answers them. Then you ask for something harmless yourself (open your downloads folder): it goes through, with Claude's own questions still asked as usual.
9. **Noise cases for Talk live** (all are expected to refuse, which is the safe side):
   a. A TV or radio talking in the background while you ask something real: the request is refused or "couldn't tell".
   b. A fan or steady noise that starts after you began talking: requests are refused until it stops or you switch Talk live off and on.
   c. A cough or a click just before you speak: the next request may be refused; ask again.
   d. Start talking the instant you switch it on: the first request is refused; repeat it.
   Tell me if you are refused much more than this, or if a stranger gets through.
10. **Undo.** Change the look (put a cap on the crab). Right-click > **Undo "…"**: the cap comes off. After you change something about permissions, the Undo row reads "can't undo the last change" and, when clicked, tells you why.
11. **To-do.** Right-click > **To-do**: add "call the dentist" due "in 2 minutes", tick one, delete one. The due item appears once at its time. (The window is hidden from screenshots on purpose.)
12. **Calendar and heads-up.** Customize > **Helpers**: paste your calendar's private iCal link and press **Save link**: the box clears and never shows it again, and the page says a link is saved. Set the heads-up to 10 minutes. Before a meeting with a Meet, Zoom or Teams link a card appears with **Join**; Join opens the link in your browser only when you press it.
13. **Morning briefing.** On the Helpers page set the briefing to a time a few minutes ahead, on any day. A card appears with the date, today's events, to-dos due and your battery and free disk space. Nothing in it is sent to Google or Claude.
14. **Focus.** Right-click > **Focus** > 25 minutes. A small "focus" badge with the time left appears; the bot stops roaming and reacting and does not say replies aloud; a permission question still comes through at once. Stop it: Mini says how many things were held.
15. **Honest statuses.** In Mini's own Claude session (not in a terminal session), ask for something that fails (for example "click the Start button" while computer control is denied, or ask Mini to tick off a to-do that does not exist): the tool's answer starts with `Status: refused` or `failed`, and Claude does not say it worked. A computer-control click that ran says `not checked`, and a question still open says `waiting for you`.
16. **Forget my voice and Voice ID off.** Both ask first and need your own click. Forget my voice: the page says there is no voiceprint, and voice then works with no gate, as before you taught it.

## Final whole-build review

Three read-only reviewers (all Sonnet 5.5, effort high) went over the job's 14 plugin commits, one per area: the runtime and secrets, the audio and consent code in the bot, and the six helpers. None found a Critical problem. Four Important problems were found and fixed in one wave (a fresh reviewer then checked the fixes and found nothing new):

1. **Quick chat and headphones could be switched on with just the runtime token.** Only your own click can now switch them on (turning them off stays open to anyone). Voice ID off already worked this way.
2. **Focus mode could lose a due reminder or to-do** while "holding" it. Now they stay due and are said once when focus ends ("3 things were held: 1 reminder, 2 to-dos").
3. **A heads-up or briefing card could go stale in the queue** and still say "starts in 10 minutes". Their time-out now starts when shown, and a heads-up for a meeting that already began is dropped.
4. **Computer control could press your Talk live shortcut** (a key sent by Claude fires a registered hotkey), starting Talk live without you. Every shortcut you set is now off limits to it.

Also fixed from the minor findings: undo no longer re-enables listening, speaking, startup or notification switches (it leaves a marker instead), two tool answers got a `Status:` line, a failed hand-off to Claude in typed chat is now reported, Talk live and the Voice tab's recording cannot run together, the bot's `live` flag can only be written by the bot itself, and the "allow Gemini" card times out after 2 minutes.

Left as known minors (in the review files): queued prompts never expire (a hand-off queued while Mini's session was off can arrive hours later; it still asks before doing anything that needs a permission), Modern Standby sleep may not end Talk live at once, `trust.json` and the `.env` are plain files, the invisible-character "Claude," trick for typed chat, an unanswered heads-up card keeps its show-time words, and about 40 more.

Checks at the end: `claude plugin validate .` passes with the known old warnings; `claude plugin test .` 124 pass; runtime tests 100 pass; type check clean; the bot's code compiles. None of this was tried with a real microphone, real Gemini, or the bot on screen: that is your test.

Correction: the commit message of Talk live (`7cdc2ce`) says the first-second gap is open. The later review (`task-12-rereview-r5.md`) found that the code in that commit already closes it.
