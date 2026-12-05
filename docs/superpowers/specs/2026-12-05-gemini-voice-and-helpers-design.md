# Gemini voice and six helpers: real-time talk, voice ID, and the best of Jarvis

Date: 2026-12-05. A side job, **not** part of Phases 5, 6 or 7 of `docs/10-build-plan.md`.

The work is all in the Mini Bot plugin, `F:\claude mini-bot`:
- the runtime, `runtime/lib/*.mjs` and `runtime/server.mjs`;
- the overlay, `runtime/overlay/*.cs`;
- the settings, `shared/config.mjs`;
- the Claude Code side, `hooks/lib/*.ts`;
- the speech installer, `runtime/speech/install.ps1`.

This document lives in `F:\mini-hub` for the same reason as the last one: the plugin's marketplace ships the plugin's whole repository. The hub and the phone app are not touched in this round.

## Intent

The owner saw two documents from another assistant, "Jarvis Remote" and its desktop half "AURA" (a Python voice assistant on Gemini Live), and asked what Mini can take from them. Two things came out of that conversation.

1. **Gemini for talking, Claude for doing.** The owner wants a real-time spoken conversation with Mini, which Gemini's Live API is made for. Small talk and simple questions should be answered by Gemini, so they cost nothing from the owner's Claude plan. Anything real still goes to Claude Code, which stays the only thing that acts on the PC. In their words: "For basic chat alone, Gemini can be used," and "for the main activities we can use Claude."

2. **Only the owner's voice gets the main access.** "If I am speaking, it should be able to recognize who's speaking, and then only it can do some of the works. If someone else is speaking means you're not supposed to give the main access to them." The voiceprint should keep learning: "trained again and again so that it can get more familiar to my voice."

On top of that, six features borrowed from Jarvis: **undo**, **honest results**, a **to-do list**, **calendar with meeting heads-up**, a **morning briefing**, and **focus mode**.

## Decisions the owner made

- **Approach A:** Gemini lives inside the bot, not inside Mini Hub.
- **The microphone is a toggle.** Switching it on starts a real-time talk with the AI; switching it off closes the microphone. There is no wake word in this mode and nothing listens while it is off. The existing "hey Mini" listener, which runs locally, stays as it is, and stays opt-in.
- **No image generation.** The free Gemini API key has no image quota, and the owner will not pay for it. It is left out and not hidden behind a setting.
- **Free key only.** Nothing in this build may need a billing account.
- **The owner gives the Gemini API key at build time**, not in a chat.
- **Six Jarvis features:** undo, honest results, to-do list, calendar and meeting heads-up, morning briefing, focus mode. Timers and reminders are already Mini's routines (`runtime/lib/routines.mjs`) and are not rebuilt.
- **Typed messages: option A.** Quick chat sends typed messages to Gemini first; off until the owner switches it on, with consent; "Claude," skips Google.
- **Commits (2026-12-05):** local commits only, one per finished task, each message naming the plugin version and the feature. Nothing is pushed. The owner pushes.
- **Testing:** the owner tests by hand. No new test suites and no Playwright. Only the type checks and the tests that already exist are run.

## The owner's standing rules this design must keep

These are quoted from earlier conversations.
- "do not silently activate microphone capture"
- "Stop active screen and microphone access when the companion stops"
- "Never let hiding the character conceal active screen or microphone capture indicators"
- "Do not fake working voice input"
- "do not expose insecure local endpoints"
- "At the end of the day, everything should come under the permission that I give."
- "It should only work on my commands... while doing some important tasks like deleting, or adding files, it should still ask for permission."
- "most importantly, put all the sensitive things in gitignore", and "let's make it as a local so that nothing else will be leaked."
- No new test suites ("I'll test it manually"), and no test or seed data.

## Goals

1. The owner switches the microphone on and talks with Mini in real time: answers start within about a second, and they can interrupt Mini mid-sentence.
2. Small talk and simple questions are answered by Gemini, by voice or typed.
3. A request for real work, spoken or typed, reaches Mini's own Claude Code session in the owner's own words, and runs under Claude Code's permissions exactly as today.
4. Once the owner has taught Mini their voice, a spoken request from anyone else gets chat only. It never reaches Claude and never changes anything.
5. The voiceprint keeps adapting to the owner's voice from very confident matches, and the owner can always reset or delete it.
6. The six helpers work on the PC, in the Claude look the bot already has.

## Non-goals

- Image generation, in any form.
- The phone. Neither the voice, the Gemini chat nor voice ID goes to the phone app in this round. On the phone the plugin's runtime must leave these parts off, and must not break (`platform.phone`).
- A wake word for Gemini, or any always-on streaming to Google.
- Voice approving anything. A spoken "yes" never answers a permission prompt, a computer-control step or a card that asks before acting; those still need a click or a tap.
- Gemini doing anything on the PC beyond Mini's own small list (below). No files, apps, clicks, browsing or messages.
- Retraining the speaker model itself. Only the stored voiceprint adapts.
- Windows' own Do Not Disturb. There is no public way for an app to switch it, so focus mode quiets Mini alone.
- Closing "distracting" apps (Jarvis does this). That would be acting on the PC.
- Undoing Claude Code's file edits. Claude Code has its own rewind for those; Mini says so instead.
- Mini Hub and the dashboard.

## Anti-goals: it fails even if it works when...

- audio reaches Google while the toggle is off, or after the companion stops, or with no visible sign that it is on;
- Gemini rewords what the owner asked before Claude sees it;
- a stranger's voice gets anything done on the PC;
- the API key, the calendar's private link or the voiceprint can end up in git, in a log, in a transcript or in Claude's context;
- Claude's answers about the owner's files are sent to Google just so they can be spoken.

## Approaches considered

- **A. Gemini inside the bot (picked).** The runtime keeps the key, and the overlay, which already owns the microphone (`Recorder.cs`, 16 kHz, 16-bit mono, 100 ms chunks, the exact input format Gemini Live wants), streams to Gemini. Real work goes through the existing prompt queue (`POST /v1/prompts`) to Mini's own session. It works wherever the bot runs, with no second app and no second talking assistant.
- **B. Gemini inside Mini Hub.** The hub's web view makes audio easy, but voice would only exist while the hub is open, beside a bot that also talks. Rejected.
- **C. Gemini only for speech-to-text, Claude still answers.** Not real-time, so it misses the point. Rejected.

## Design

### 1. The Gemini key

- **Where the owner puts it.** A new **Voice & Gemini** page in the bot's Customize window, with a password-style field, a **Check** button, a **Remove** button and a link to Google AI Studio. No slash command takes the key, so it can never land in a Claude Code transcript.
- **How it is kept.** The overlay sends it once to the runtime, over the existing authenticated loopback API, on an overlay-only route (`fromOverlay`). The runtime stores it in `%APPDATA%\ClaudeMiniBot` encrypted with Windows DPAPI for the current user. That folder is outside every repository. The runtime holds the plain key in memory only.
- **What Check does.** It lists the models the key can use and records which chat model and which Live (voice) model are available on the free tier. Model names are chosen there at build time, never hard-coded from memory; the latest Flash chat model and the native-audio Live model are expected. If no Live model is available, voice says so plainly ("Your key can't do live voice") instead of pretending.
- **Where the key goes.** Only the runtime calls Gemini's text API with the key. For voice, the runtime mints a **short-lived ephemeral token** (Gemini's Live API offers these) and gives the overlay that token, never the key.
  - *Builder:* if ephemeral tokens turn out to need a paid tier, or don't work from this setup, fall back to the overlay holding the key in memory for the length of one talk, and write down which happened.
- **Never shown back.** The key never appears in state, logs, `/v1/state`, notices or error messages. Errors say "the key was refused", never the key.
- **One more record.** The key doesn't go in `shared/config.mjs` settings either, because settings are synced into sessions.

### 2. The front door: who answers

Every message to Mini goes through one small router in the runtime.

- **Typed messages** go to Gemini first when **Quick chat by Gemini** is on. The owner chose this (option A of the builder check). It is **off until the owner switches it on**, behind the same `gemini` consent as Talk live, in plain words: "Everything you type in the bot is sent to Google's Gemini first, which decides whether to answer or hand it to Claude. On Google's free tier, Google may use it to improve its products. Start a message with 'Claude,' to keep it from Google."
  - A message that starts with "Claude," or "Claude:" goes straight to Claude.
  - So does any message with an attachment, a screenshot or a slash command, exactly as today.
  - With no key, or Quick chat off, everything goes to Claude as today.
- **Spoken messages, toggle on** go to Gemini Live (section 3).
- **Spoken messages, toggle off** (the existing "hey Mini" and mic-button path) go to Claude as today. Only the voice ID gate (section 4) is added to them.

**Gemini gets a short system instruction and these tools:**
- `ask_claude()`: "the person wants something done, looked up on this PC, the phone or the web, or anything about their files, code or apps".
  - It takes **no text from Gemini.** The runtime sends Claude the person's own words: the typed text, or, in a talk, the Live API's transcript of the person's last turn. Gemini can't reword the request.
- **Mini's own small tools** (section 5): `todo_add`, `todo_list`, `todo_done`, `calendar_today`, `focus_start`, `focus_stop`, `remind_me` (a "say" routine), and `undo_last`. These only touch Mini's own data. They are owner-only under voice ID, like `ask_claude`.
  - **Their answers never go to Google** (my call, from the builder check). The runtime shows what `todo_list` and `calendar_today` return in the bot's bubble, and the local Windows voice reads it. Gemini's tool result is only "shown to the person". So to-do text and event titles, attendees and descriptions never reach Gemini. Invite text, which other people write, can therefore never steer Gemini's tools either.

**What Gemini is told:** it is Mini's voice for conversation, it answers small talk and general questions itself, and it must use `ask_claude` for anything else. It must never say it did something it didn't do. When unsure, it hands off.

**When Claude takes over:**
- Gemini's turn gets an immediate tool result ("sent to Claude"), and Gemini says one short line such as "On it, I've passed that to Claude."
- This doesn't depend on asynchronous function calling, which not every Live model supports.

**Claude's answer is never sent to Google:**
- It reaches the bot the way spoken replies do today (activity streaming in `hooks/lib/bridge.ts`).
- It is shown in the bot's reply bubble and read aloud by the **local Windows voice** (`System.Speech`, as today). Gemini's voice is not used for it.
- While Windows reads Claude's answer during a talk, the overlay stops sending microphone audio to Gemini, so the answer can't leak through the speakers either.
- Gemini is told only "Claude finished" or "Claude failed", so a follow-up like "what did it say?" goes back to Claude.

**Which Claude session** (my call). `ask_claude` always goes to **Mini's own session**, never to a terminal the owner happens to have open. It runs under that session's own permissions, and the bot shows its replies, so the local voice can read them. If Mini's own session is off (`assistant.session`, off by default), Mini says "Switch on my Claude session so I can hand things over" and offers the existing consent. It never starts the session on its own, and the request is not lost: typed text stays in the box.

**Staying with Claude** (my call). Once a message has gone to Claude, the router keeps sending typed messages to Claude while Claude is working, while it is waiting on an answer from the person, and for **5 minutes** after its last reply. So "the second one" after "which file?" reaches Claude. Starting a message with "Gemini," sends it to Gemini regardless. The bubble's label shows who will get the next message.

**Who said what.** The reply bubble carries a small label, **Gemini** or **Claude**, so the owner always knows who answered.

**When Gemini fails** (no key, quota reached, network down), Mini says so once, and typed messages go to Claude. The live toggle switches off with the reason shown. Nothing is quietly retried in a loop.

### 3. The microphone toggle and the real-time talk

**The toggle:**
- A **Talk live** switch in the bot's right-click menu.
- An optional hotkey, shown in the existing hotkey settings and empty by default.
- A spoken "stop talking" or "switch off the mic" while it is on.

**Turning it on, the first time:**
- It needs its own consent, separate from today's local "mic" and "listen" grants, because this one sends audio to Google.
- The consent text says exactly that: "While Talk live is on, what you say is streamed to Google's Gemini to answer you. On Google's free tier, Google may use it to improve its products. Nothing is sent while it is off."
- The grant is stored like the others (`runtime/lib/trust.mjs`, a new kind such as `gemini`). Anyone can lower it; only the owner, in the bot, can raise it.

**While it is on:**
- The red microphone indicator already used for listening shows the whole time.
- The bot shows a distinct "live" ring, and the tray icon says so.
- Hiding the bot doesn't hide the indicator. That's an existing rule, applied to the new mode.

**It switches off by itself when:**
- the companion stops, the PC locks or sleeps, or the bot is turned off;
- Gemini reports an error, the quota runs out or the network drops for more than a few seconds;
- nobody has spoken for **10 minutes** (my call: a forgotten toggle shouldn't stream all evening). A notice says why.

**Every start begins off.** It is never restored on restart.

**Audio:**
- **In:** the overlay's existing `Recorder` chunks (16 kHz mono PCM) go to the Live session.
- **Out:** Gemini's 24 kHz PCM is played through a new small `waveOut` player in the overlay, next to `Recorder.cs`.
- **Interrupting:** when Gemini signals that the person talked over it, the player drops what it had queued.

**Echo.** The default is **half-duplex**: the microphone isn't sent while Mini is speaking, so Gemini can't hear itself. A **I use headphones** switch on the Voice page allows talking over Mini.

**Long talks.** A spoken-audio session has a time limit (about 15 minutes without compression). The builder turns on context compression and session resumption, so a long talk continues instead of ending.

**What the person sees.** The words they said and Gemini's words appear in the bot's bubble as they come (the Live API gives transcripts of both), so the voice is never "fake working".

### 4. Voice ID: only the owner gets the main access

**The engine:**
- A local speaker-recognition model runs on the PC, through **sherpa-onnx** with a small speaker-embedding model (about 25–30 MB).
- It is installed once with the existing `/mini-bot speech install` (`runtime/speech/install.ps1`), with pinned hashes, as Whisper is today. Nothing about the voice leaves the PC for this.
- *Builder:* call it from the overlay, which already has the audio, either through sherpa-onnx's C API by P/Invoke or through its command-line tool. Pick whichever is reliable under the `Add-Type` build, and write down which.

**Teaching it (Voice & Gemini page > Learn my voice):**
- The owner reads five short sentences on screen.
- Each becomes one stored sample (an embedding). The voiceprint is the set of them.
- The page says what this is: "a voiceprint of you, kept only on this PC, encrypted."

**Checking each turn:**
- Each stretch of speech the overlay already cuts by loudness is scored against the voiceprint before anything acts on it.
- There are three results:
  - **Owner:** full access. `ask_claude` and Mini's own tools work, and Claude Code's permissions still apply on top.
  - **Someone else:** chat only. Gemini answers, but `ask_claude` and every Mini tool are refused **by the runtime, not by Gemini's judgement**, and Gemini is told to say "Sorry, only the owner can ask me to do that."
  - **Not sure** (too short, too noisy): treated as someone else, and Mini says it couldn't tell. Speaking again, or typing, fixes it.
- The same gate applies to the old local voice path (toggle off, "hey Mini"): a voice that isn't the owner's gets "only the owner can ask me to do that" and nothing goes to Claude.
- Typed messages count as the owner. Whoever is at the keyboard is the PC lock's business.

**Until a voiceprint exists,** voice works as today with no gate, and the Voice page suggests teaching it.

**Adapting ("trained again and again"):**
- A turn scored as the owner **with very high confidence** (well above the owner threshold) adds its sample to an **adaptive set**, at most one per minute, capped at 30 and rolling out the oldest.
- The five enrolment samples are never rolled out, so the voiceprint can't drift away from the real owner.
- The page shows when it last learned.
- **Reset to my first recording** drops the adaptive set. **Learn my voice again** re-enrols. **Forget my voice** deletes everything.

**Storage.** Samples sit under `%APPDATA%\ClaudeMiniBot\voice\`, DPAPI-encrypted. Other people's audio and embeddings are scored and dropped, never stored.

**Honest limits, said on the Voice page:**
- A recording or an AI clone of the owner's voice could fool it, and a cold or a noisy room could make it miss.
- That's why it only narrows what is allowed. It never skips a permission prompt.

**Thresholds** are set by the builder on the owner's own enrolment, using the model's usual operating points, and kept in one place so they can be tuned.

### 5. The six helpers

Each one works from the bot (menu or panel), from Claude (a small tool in `hooks/lib`), and, where it says so, from Gemini's own tools. All are on the PC only.

**1. Undo (Mini's own changes)**
- **What it covers** (my call, from the builder check). The last 10 changes made through the bot's own menus and Customize window, or through Mini's tools. It makes no difference who asked. It covers:
  - look, add-ons and moves;
  - harmless settings: display, sound, status strip, heads-up and briefing times;
  - to-dos;
  - focus mode;
  - the calendar link set or removed.
- **What undo never does: it never loosens a gate.** Undo cannot raise `assistant.permissions`, `computer.level` or `blockedApps`, and it cannot raise any trust grant (`listen`, `full`, `mic`, `gemini`). A change that tightened one of those is simply not undoable, and Mini says so. Undoing the removal of a routine that runs a Claude prompt brings back the same "Add it" confirmation card as adding it new, in the bot, with the owner's click. Spoken or Claude-triggered undo therefore can't get around any existing question.
- **How it works.** Each change records its own inverse in a small journal in the runtime, kept on disk. It is written at the one place the runtime accepts changes (`change()` in `runtime/lib/runtime.mjs`) and in the helpers' own stores.
- **How to use it:**
  - right-click > **Undo "<what it was>"**;
  - spoken "undo", through the owner-only Gemini tool or the local spoken commands (`SpokenCommand` in `LiveVoice.cs`);
  - a Claude tool, `mini_undo`.
- **Not covered:** computer-control clicks and Claude's file edits. Mini says plainly what it can't undo, and points to Claude Code's own rewind for file edits.

**2. Honest results**
- **What changes.** Every Mini tool answer to Claude (`hooks/lib/*.ts`) starts with one status line:
  - `Status: done`
  - `Status: not checked` (it ran, but the result wasn't confirmed)
  - `Status: failed`
  - `Status: waiting for you`
  - `Status: refused`
- **The instruction.** Mini's session instructions (`runtime/lib/keeper.mjs`) and the plugin's notes tell Claude never to report anything better than the status says.
- **The bubble.** The bot's reply bubble shows "waiting for you" and "failed" visibly, instead of only in text.

**3. To-do list**
- **What it holds.** Items with optional due dates, stored by the runtime (a JSON file in `%APPDATA%\ClaudeMiniBot`).
- **Where you see it.** A **To-do** panel in the bot's menu, in the Claude look: add, tick, delete.
- **Tools.**
  - For Claude: `todo_add`, `todo_list`, `todo_done`.
  - For Gemini: the same, owner-only.
- **Due items.** They show in the morning briefing and as a reminder card at the due time, through the existing routines machinery.
- **Limits.** 200 items, 300 characters each.

**4. Calendar and meeting heads-up**
- **Setup.** The owner pastes their calendar's **private iCal link** (Google Calendar's "secret address in iCal format") on the Voice & Gemini page's sibling page, **Calendar**. It is kept DPAPI-encrypted like the key, because that link opens their whole calendar.
- **Reading it.** The runtime fetches it every 15 minutes and reads it with a small built-in parser. The plugin has no dependencies, so none are added. The parser covers single events, all-day events, time zones, and the common repeat rules: daily, weekly with days, monthly, interval, count, until, and excluded dates.
- **Heads-up.** It comes **10 minutes before** an event (adjustable, or off) as a card. If the event holds a Meet, Zoom or Teams link, the card has a **Join** button that opens it in the browser when the owner clicks it. The heads-up is said aloud only if "say heads-ups aloud" is on.
- **Tools.** `calendar_today` (read-only) for Claude, and owner-only for Gemini.
- **Event text is untrusted.** Invites come from other people, so every answer that carries event titles or descriptions is wrapped in the plugin's existing untrusted-content line (see `hooks/lib/hub.ts`).

**5. Morning briefing**
- **When.** At a time the owner picks, daily or on weekdays (off by default). If the PC was off and comes on within 90 minutes, it still runs once; after that, that day's briefing is skipped.
- **What it says.** A good-morning card with:
  - the date;
  - today's events;
  - to-dos due today and overdue;
  - battery and free disk, from the PC-status sensors already in Mini alive.
- **How it's made.** It is **built locally from a template**, so it costs no Claude usage and sends nothing to Gemini. It is read aloud by the Windows voice if the owner turns that on.

**6. Focus mode**
- **Starting it.** From the menu ("Focus for 25 / 50 / 90 minutes / until I stop"), by voice through Gemini's owner-only tool, or with a Claude tool.
- **What it quiets.** Idle roaming, reactions, notices and spoken replies are held back.
- **What still comes through.** Permission prompts, computer-control questions and anything Mini needs the owner to answer.
- **What you see.** A small "focus" badge on the bot, with the time left.
- **Ending it.** It ends on its own when the time is up, or on Stop.
- **Windows' own Do Not Disturb is not touched** (see Non-goals).

### 6. Settings and privacy, together

**New settings in `shared/config.mjs`**, under a new `voice` group, with the same validation style as `live`:
- Quick chat on/off;
- headphones on/off;
- the Talk live hotkey;
- voice-ID on/off;
- the heads-up minutes;
- the briefing time and days, and whether it's said aloud;
- the focus default.

**Secrets are not settings.** The Gemini key, the calendar link and the voiceprint live in DPAPI files beside the runtime's other data, never in settings, which are synced into sessions.

**The repository's `.gitignore`** gets entries for any local file names the builder introduces inside the repo. None should exist there, but the rule stands: "put all the sensitive things in gitignore".

**The Voice page's "What goes where"** is shown in plain words:
- Google sees what you say while Talk live is on, and, while Quick chat is on, everything you type in the bot except messages that start with "Claude,".
- Claude sees requests handed to it.
- Nothing else leaves the PC. Your voiceprint, calendar link and key stay on this PC.

## Left to the builder

- The exact Gemini model names, chosen by **Check** on the owner's key.
- Whether ephemeral tokens work on the free tier, with the fallback above.
- How sherpa-onnx is called (C API or CLI), and which embedding model, with its hash pinned.
- The voice-ID thresholds.
- The plugin version: **0.9.2**, because 0.10.0 belongs to Phase 5's plan. Update the later plans' references, as Mini alive did.
- How the runtime's routes are named, and the Customize pages' layout in the existing Claude look.
- Changes to existing tests where behaviour changes. **No new test suites.**

## Done when

The owner, on their PC, can:
- switch Talk live on, chat with Gemini in real time, interrupt it, and switch it off, seeing the indicator the whole time;
- ask, by voice and typed, for something real, and see Claude do it in their own words, with Claude's answer read by the local voice;
- have someone else ask for something real and be refused, while chat still works;
- see the voiceprint learn, reset it and forget it;
- undo a change of look, use the to-do list, get a meeting heads-up with Join, get a morning briefing, run focus mode, and see honest statuses in Mini's tool answers.
