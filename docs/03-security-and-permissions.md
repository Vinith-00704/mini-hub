# 03. Security and permissions

The point of the whole project is that the owner can give Mini a lot and still be the one in charge. This page is
the contract for that. The other pages must agree with it.

## What is being protected, and from what

| Protect | From | How |
|---|---|---|
| The owner's say over what Mini does | Mini acting beyond what was allowed, by mistake or because a page or message it read told it to | Grants, risk levels, approvals that only a person can give, the audit log, the stop button |
| Personal data at rest | Another Windows user, a lost or stolen PC or phone, a copied folder | Encrypted databases with keys held by the operating system's own key store |
| Personal data in transit | Other devices on the home network | An encrypted link with a pinned certificate and a token per device |
| The hub's doors | Other programs on the PC, web pages in a browser, anything on the internet | Local-only addresses, tokens, a dashboard only the shell's window can load, nothing public by default |
| The repository | Secrets and personal data being committed | `.gitignore`, made-up test data, a check before each phase is handed over |

**Out of scope, said plainly:** a program already running as the owner on the PC, or with root on the phone, can
read anything the owner can. Nothing here stops that, and nothing claims to. The same is true of the Mini Bot today.

## Who is calling

Every request to the core is from one of five callers. The caller decides what is possible.

| Caller | Who it is | How it proves it | May |
|---|---|---|---|
| **person** | The owner at the dashboard | The **person key**: 32 random bytes the shell makes at each start, gives to the core over its standard input and to the dashboard window through Tauri. Never on disk, never in an environment variable or a command line. | Everything: see all data, grant and revoke, approve, pair and remove devices, change settings, delete data, resume after a stop |
| **agent** | Mini: Claude Code calling `hub_*` tools | The **agent token** in `hub.json`, readable by programs running as the owner | Read what grants allow; ask for actions; stop. Never: grant, approve, pair, remove, delete, read the audit log of others' actions, resume |
| **device** | A paired device | Its own token, issued at pairing and stored only as a hash in the hub | Send its own events, answer commands sent to it, read its own settings |
| **voice** | Someone speaking to the Echo Dot | Amazon's signature on the request. The turn it starts in Mini's session is marked as a voice turn, and every tool call Mini makes during it reaches the core marked the same way (see "A turn started by voice"). | Ask Mini a question; run actions the owner marked "safe by voice". Never anything else. |
| **system** | The core itself (a scheduled sync, a cleanup) | n/a | Housekeeping only. Logged like everything else. |

On the phone, the same split exists inside the phone app: **person** is the owner using the app's own screens,
**agent** is Claude Code in Termux calling `phone_*` tools with the token the app issued, and the app is the judge.

### Why the agent token is weaker on purpose

Mini's Claude Code session can read files as the owner, so it can read `hub.json`. That is fine: the agent token
only opens what the grants allow, and it cannot change the grants. The person key is what changes things, and it
exists only in the memory of the shell, the core and the dashboard window. This is the same arrangement as the
Mini Bot's overlay key, and the same rule goes with it:

> No program, script, test or model answers a consent question, sends the person key, or writes a grant or an
> approval into the database directly. If a safety check blocks such a thing, it is right.

## Two switches for every kind of data

For each kind of data a device can supply there are two separate choices, **set per device** (two phones, or two
mail accounts, each have their own):

1. **Collect**: is it recorded and brought to the hub at all? `off` or `on`.
2. **Mini may use**: may the agent read it or act with it? `off`, `ask` or `on`.

The owner can keep their call history on the dashboard for themselves (collect on) while Mini has no access to it
(Mini may use: off). A new connection starts with collect **off** and Mini **off**; the owner turns on what they want.

Connectors whose devices share one decision (`home`, `alexa`) have one switch per scope for the whole connector.

### The three lists

Mini on the PC and Mini on the phone are separate sessions on separate devices, and a command from the PC to the
phone is a third thing. So there are three lists, each decided on the device it protects:

| List | Lives on | Decides |
|---|---|---|
| **Mini may use** (per device, per scope) | The hub | What Mini's session on the PC may read from the hub and do through it |
| **Mini on this phone** (per scope) | The phone app | What Mini's session on the phone may read and do on the phone |
| **From my PC** (per scope) | The phone app | What a command arriving from the hub may do on the phone, whether the owner pressed it on the dashboard or Mini asked for it there |

### Sharing one thing by hand

When the owner presses **Ask Mini** on one item in the dashboard (one message, one mail), that item goes to Mini
with the prompt, whatever the "Mini may use" switch says. The owner's own press is the yes for that one item, as
it is for "summarize this page" in the bot. It is logged as "you shared 1 message with Mini". The switch stays
as it was for everything else, and the button says "This shares this item with Mini" when the switch is off.

## Scopes

A scope names one thing that can be granted. This is the canonical list; `protocol/src/scopes.ts` mirrors it.

| Scope | What it covers | Kind | Default |
|---|---|---|---|
| `phone.calls.read` | Call history: who, when, how long, missed or not | read | off |
| `phone.messages.read` | SMS, and messages seen as notifications from chat apps | read | off |
| `phone.notifications.read` | Other notifications | read | off |
| `phone.usage.read` | Battery, which apps were used and for how long | read | off |
| `phone.location.read` | Where the phone is (a later phase) | read | off |
| `phone.screen.read` | What is on the phone's screen now | read | off |
| `phone.control` | Tapping, typing and opening apps on the phone | act | off |
| `phone.reply` | Sending an SMS, answering through a notification, placing a call | important | off |
| `phone.media.read` | What music is playing on the phone, and in which app | read | off |
| `phone.media.control` | Play, pause, next, previous, and playing a song by name on the phone | act | off |
| `mail.read` | Reading and searching mail | read | off |
| `mail.change` | Marking, flagging, writing a draft, archiving (act); deleting (important) | act | off |
| `mail.send` | Sending mail | important | off |
| `pc.status.read` | This PC's state: battery, memory, disk, whether the Mini Bot is running | read | off |
| `pc.power` | Locking this PC (act); sleep, restart, shut down (important) | act | off |
| `home.read` | The state of home devices | read | off |
| `home.control` | Switching and setting home devices | act | off |
| `echo.speak` | Making the Echo Dot say something or change its volume | act | off |
| `voice.alexa.ask` | People in the room may ask Mini questions through the Echo Dot | read | off |
| `voice.alexa.private` | Answers spoken through the Echo Dot may include private data (messages, mail, calls) | read | off |

The "Kind" column is the scope's usual risk; each action's own risk is fixed in its connector (`06`).

The phone has one scope of its own, not in this list or the hub's: `phone.status.read` ("Phone status", read,
off), the "Mini on this phone" switch for Mini's `phone_status` tool. It has no Collect or "From my PC" switch of its
own and is not sent to the hub (the protocol lists it apart, in `PHONE_ONLY_SCOPES`, so the hub offers no grant for it, yet a
`mini_action` may name it as its `scope`); it also needs Collect on for `phone.usage.read` (`08` > The hands endpoint).

The PC's own access (screen, microphone, computer control, full access) stays with the Mini Bot's permission
system. The hub shows those switches and links to the bot for changing them; it does not duplicate them.

Which scope lets the agent read which event type is in `04` ("Event types"). Two fixed rules sit beside the
table: the agent may always read the record of **its own** actions (`mini_action`, and its own audit rows), and
it may never read `system` or `voice_request` events.

A connector that is added later brings its own scopes, named `<connector>.<thing>.<verb>`.

## Risk

Every action a connector offers has one risk level, fixed in code, not chosen at run time.

| Risk | Means | Examples | Needs |
|---|---|---|---|
| `read` | Looks, changes nothing | List calls, read a mail, a device's state | The scope's grant |
| `act` | Changes something that is easy to see and easy to undo | Lamp on, volume up, ring the phone, open an app | The scope's grant |
| `important` | Sends, deletes, pays, or changes something that is not the owner's alone or cannot be undone | Send a message or mail, delete anything, unlock a door, confirm a purchase, change a password or a setting that affects security | **An approval every time**, whatever the grant says |

Rules:

- With the grant **off**, the action is refused and Mini is told it is not allowed.
- With the grant on **ask**, the action waits for an approval.
- With the grant **on**, `read` and `act` actions run and are logged. `important` actions still wait for an approval.
- An action whose target is a lock, an alarm, a camera, a garage or anything that keeps the home safe is
  `important`, whatever kind of device it is.
- Unknown is `important`. A connector action with no declared risk does not load.

## Approvals

- An approval is a question about **one** action, shown with what will happen in plain words: "Send this SMS to
  Asha: 'Running 10 minutes late'?" The exact text, recipient or target is on screen. Nothing is summarized away.
- **The hub's approvals are answered in the dashboard only**, with the person key (a card on every screen, and
  the Approvals list). The Mini Bot on the PC shows that an answer is needed and opens the dashboard; it does not
  carry the hub's Yes and No in version 1 (`09`). No device, and no token of any kind, can answer one.
- **The phone has its own approvals**, in its own database, answered on the phone's own screen. They arise in two
  ways: Mini on the phone asks for something whose "Mini on this phone" switch says ask (or that is `important`);
  or a command from the hub arrives for something whose "From my PC" switch says ask.
- **Asked once where the owner is.** An `important` action that the owner started or approved on the dashboard
  arrives at the phone marked so, and the phone does not ask again if its "From my PC" switch for that scope is
  **on**. The phone takes the paired hub's word for it: that is what pairing means. Setting the switch to **ask**
  makes the phone ask as well; **off** refuses.
- It expires (default 2 minutes) and then counts as "no". A second identical request needs a second approval.
- When the hub starts, every approval still waiting from before is expired (with the refused row its request would
  have had in the audit log): what runs on a yes lived in the hub that stopped, so a late Yes on such a card answers
  "This question has expired. Ask Mini again." instead of doing nothing.
- "Always allow this" is offered only for `act` actions, sets that scope's grant to **on**, and says so. It is never
  offered for `important` actions.
- The accessibility service never acts in the Mini app's own windows, in Termux, in Android's settings or system
  screens or consent dialogs, or in a password manager, and a gesture it makes never counts as the owner's Yes (`08`).

## The audit log

- One row for every read by the agent (a ticket poll: one row, when it first gets the answer), every action by anyone,
  every approval and refusal, every grant change, every pairing and removal, every start and stop, and every
  stop-button press.
- One exception, the quiet read: a frequent poll (`media_now`, the music poll, every 30 s) writes no row when it is done,
  on the hub (`ActionDef.quiet`) or on the phone (`Runner.audit = false`); a refused, failed or waiting one still does.
- Each row: when, who (caller and detail), what, on what, the risk, the outcome, and the hash of the row before
  it plus its own. A broken chain shows in the dashboard as a warning.
- The agent can read only the rows about its own actions. Nothing can edit a row. Only the person can export or
  clear the log, and clearing writes a row that says it was cleared.
- **Pruning** (Settings > Data, a year by default, `04` > What is kept): rows older than the owner keeps go in one
  transaction, and the hash of the newest row removed is kept as the chain's anchor (`meta` `auditAnchor`). The
  check walks from the anchor instead of from zero, and a new row on an emptied log chains to it, so the chain stays
  checkable. A `system` row `prune-audit` with `{ count }` says how many went. Backups never carry the audit log.
- The phone keeps its own log the same way and sends it to the hub as events.
- Message and mail **text is not copied into the log**. The log says "read 3 messages from Asha", with the event ids.

## The stop button

Always on screen in the dashboard, on the tray menu, on a global key, in the bot's menu, and in the phone app.

**Stop Mini** (one press):

- The core refuses every agent and voice request from then on.
- It tells the Mini Bot runtime to end computer control and release the screen and the microphone.
- It tells each linked phone to stop: any control in progress ends, and Mini on that phone is stopped too, with
  "Stopped from your PC" on its screen. A stop command needs no switch and is never refused.
- Every waiting approval is answered "no".
- The record keeps being collected, and the dashboard keeps working: stopping Mini does not blind the owner.
- Only a person can resume. **Resume** on the dashboard resumes the PC. A phone is resumed on the phone.

**Stop on the phone** stops Mini on the phone and any control from the PC, at once and whether linked or not. When
linked it also offers "Stop on my PC too", which the hub always honours. Resuming the phone does not resume the PC.

**Disconnect everything** (in Permissions, with a confirmation): Stop Mini, plus close the device link and the Alexa tunnel.

A device that is switched off or away cannot be told to stop. The phone has its own stop button for that reason.

## A turn started by voice

Words spoken to the Echo Dot become a prompt in Mini's ordinary session on the PC, so the limits on voice cannot
rest on what the prompt says. They are enforced in two places, for the whole of that turn:

- **In the Mini Bot plugin.** The prompt is queued with the source `room`. While a turn that began from a `room`
  prompt is running, the plugin's tool hook refuses the bot's own tools that touch the PC (computer control,
  looking at the screen, reading a page, full access) with "not available by voice from the room", and marks
  every `hub_*` call it makes with `x-hub-origin: voice`. The model cannot change either: both are in the hook's code.
- **In the core.** A call marked `voice` may read an event type only if its scope's "Mini may use" is **on** and,
  for calls, messages, mail and notifications, `voice.alexa.private` is on as well. It may run an action only if
  that action is ticked "safe by voice". Anything that would need an approval is refused at once; no approval is created.

A turn the owner starts at the bot or the dashboard is not a voice turn, even if it follows one.

## Mini's own tools on the phone

Claude Code has tools of its own (running commands, reading and writing files, fetching web pages). On the PC
they are governed by Claude Code's own permission system and the Mini Bot's rules, as today. On the phone they
could reach the phone around the phone app (Android's `am` command, Termux's own helpers, a direct call to the
hands endpoint), so the phone session is started with them shut. The limits are Claude Code's command-line flags in
`~/.mini/session.sh`, which the app's start script writes afresh at every start (so nothing can keep a change to it);
they are not a Claude Code settings file, and the app never writes Termux's or Claude Code's settings
(`08`, "Mini's brain on the phone"):

- Permission mode `dontAsk`: anything not allowed in advance is refused without a question, so a session with
  no terminal on screen can never hang on a prompt.
- Allowed (`--allowedTools`): the `phone_*` tools, the Mini Bot's own harmless tools (routines, bot design), and
  reading and writing files inside one work folder (`~/.mini/work`):
  `mcp__mini-bot__phone_status`, `mcp__mini-bot__phone_read`, `mcp__mini-bot__phone_look`, `mcp__mini-bot__phone_act`,
  `mcp__mini-bot__phone_set`, `mcp__mini-bot__phone_send`, `mcp__mini-bot__add_routine`,
  `mcp__mini-bot__list_routines`, `mcp__mini-bot__remove_routine`, `mcp__mini-bot__design_bot`,
  `mcp__mini-bot__get_bot`, `Read(~/.mini/work/**)`, `Edit(~/.mini/work/**)`.
- Refused (`--disallowedTools`): running commands, web search and fetch (a message read with `phone_read` could
  otherwise be sent to a web address), Claude Code's own questions and plan mode, and the files that hold keys or
  settings: `Bash`, `NotebookEdit`, `WebFetch`, `WebSearch`, `AskUserQuestion`, `EnterPlanMode`, `ExitPlanMode`,
  `Read(~/.mini/home/**)`, `Read(~/.mini/tmp/**)`, `Read(~/.claude/**)`, `Read(~/.claude.json)`, `Read(~/.termux/**)`,
  `Edit(~/.claude/**)`, `Edit(~/.termux/**)`, `Edit(~/.mini/*.sh)`, `Edit(~/.mini/tmp/**)`, `Edit(~/.mini/work/.claude/**)`,
  `Edit(~/.mini/work/.mcp.json)`.
  Deny wins over allow in Claude Code, so the work folder's `.claude/` and `.mcp.json` stay shut and Mini cannot
  widen its own limits from inside its folder. Anything in neither list (any other file) is refused by `dontAsk`.

The owner's own Claude Code settings in Termux still apply on top of these flags; the app's setup screen reads them
and says when they allow more. The owner can open this up in `11` (D14). Until then, the phone app's switches are
the only way to the phone.

## Keys and secrets

| Secret | Kept where | Notes |
|---|---|---|
| Hub database key | Windows Credential Manager | Made at first start. Given to the core over standard input by the shell. |
| Person key | Memory only | New at every start of the shell. |
| Agent token | `hub.json` in the data folder | New at every start of the core. |
| The hub's certificate and private key | The data folder, private key encrypted with the database key | Made at first start. Devices pin its public-key hash at pairing. Making a new one means pairing again. |
| Device tokens | The device's own key store. The hub keeps a hash only. | Removing a device deletes the hash. |
| Mail password or token, the Alexa skill's id, any home-device keys | Inside the encrypted database | Shown in the dashboard as "set", never shown back |
| Phone database key | Android Keystore | Never leaves the phone |
| The phone's overlay key and hands token | Memory only (the phone app, and Mini's runtime in Termux) | New at every start of the brain. They reach the runtime only on the start script's standard input and through a one-use fifo; never on a command line, in an environment variable, a file or a log. The app sends the overlay key (with the runtime's token) only to a runtime that has just proved itself (`08`); the hands token reaches the runtime only once, through the fifo at the start. The fifo sits in `~/.mini/tmp` (mode 700), which is not Claude Code's temporary folder and which Mini's session may neither read nor change. |
| The phone runtime's token | Memory in the app; `~/.mini/home/runtime.json` in Termux (denied to Mini's session by name) | Made by the runtime at each start; reaches the app only in the start script's `MINI_READY` line, through the app's own pending intent |
| Residual: Termux's own logs | Termux | At Termux's log level **Verbose** it logs the start command's standard input (the overlay key, the hands address and token); at **Debug** it logs the script's output (the runtime's token). If Termux cannot hand the answer back to the app (the app was force-stopped during a start) and its plugin error notifications are on, the notification's report holds the same. The default level, **Normal**, logs neither: keep Termux at Normal. The setup screen checks it (Task 6 of Phase 3). |
| Residual: the moment after the phone runtime dies | Loopback | The proof and the keyed request after it are two connections. A program that takes the runtime's port in the milliseconds between them (after the runtime died) could get one keyed request: the overlay key and the runtime's token, which then fit no runtime, since every start makes new ones. Accepted as residual risk. |
| Residual: the phone's copy of Mini Bot | `~/.mini/plugin` in Termux | The first clone and every Update Mini Bot take the head of the Mini Bot repository's default branch, checked only by HTTPS and git, not pinned or signed. That code runs as Mini's runtime and plugin, next to the keys. Accepted as residual risk: the repository is the owner's own. |
| The Gemini key, the calendar's private link, the voiceprint (Mini Bot 0.9.2, PC only) | Files encrypted for the current Windows user in `%APPDATA%\ClaudeMiniBot` (`secrets`, `voice`) | Never in settings, state, logs, git or Claude's context. The key arrives through `%APPDATA%\ClaudeMiniBot\.env` (git-ignored), which Mini empties once it has stored the key (see "Gemini for talking only"). |
| The phone app's signing key | A keystore file outside the repository or in `local/`, with its passwords in an ignored properties file | Losing it means the next version cannot be installed over the old one |

Logs never contain a secret, a message body, a mail body, or a full phone number or address: the logger redacts
by field name, and tests check it.

## Gemini for talking only

Set 2026-12-05, for the Mini Bot plugin's voice and chat (the design is
`superpowers/specs/2026-12-05-gemini-voice-and-helpers-design.md`). It changes the "one brain, no API key path" rule
for talking only, and for nothing else.

- **What Gemini may do:** chat and a real-time spoken talk, and hand a request to Mini's own Claude Code session.
  It never touches files, apps, the screen, browsing or messages. Its only tools are `ask_claude` (which takes no
  text from Gemini: the runtime sends Claude the owner's own words) and a few of Mini's own small helpers
  (to-dos, calendar, focus, a reminder, undo). Claude Code stays the only thing that acts on the PC, under its own
  permissions.
- **What reaches Google:** typed messages only while Quick chat is on (off until the owner turns it on with consent),
  and never a message that starts with "Claude,"; speech only while Talk live is on, with the microphone mark shown.
- **What never reaches Google:** Claude's answers, to-do text, event titles, attendees and descriptions, the
  calendar link, the key, the voiceprint, files, screenshots, attachments and slash commands.
- **The key and the other secrets:** the Gemini key, the calendar's private link and the voiceprint are kept only as
  files encrypted for the current Windows user, in the bot's data folder (`%APPDATA%\ClaudeMiniBot`), outside every
  repository. They are never in settings (which are synced into sessions), state, logs, notices, error text, git or
  Claude's context. Windows encryption protects them from other Windows accounts and from a copied file, not from a
  program running as the owner.
- **How the key is given (2026-12-05, the owner's choice):** by pasting it after `GEMINI_API_KEY=` in
  `%APPDATA%\ClaudeMiniBot\.env`, a file the bot makes and `.gitignore` covers. The runtime reads it on its
  15-second tick, stores the key encrypted, blanks the line and says so once in the bot. So the key is plain text in
  that file for a short while, and only there. There is no key box in the bot and no command or chat takes the key.
  The routes that store or remove it answer only to the bot's own window. Consent is still separate: the key alone
  switches nothing on; Quick chat and Talk live each need the owner's own click on a card.
- **Voice gets a short-lived token, not the key,** where Gemini allows it; when the key cannot make one, the bot
  holds the key in memory for that one talk and sends it in a header, never in an address.
- **Voice ID is a lock on the door, not a vault.** Once a voiceprint exists, a spoken request from a voice that is
  not the owner's, or that cannot be told, is refused by the runtime, not by Gemini: no request reaches Claude and no
  helper acts. It narrows what is allowed and never skips a permission question; a recording or an AI copy of the
  owner's voice could fool it, and a cold or a noisy room can make it miss. It refuses on doubt, so it will sometimes
  refuse the owner. Only the owner's click in the bot can switch it off or forget the voiceprint; nothing holding only
  the runtime's token can. Typed messages count as the owner.
- **Other safe-side limits:** undo never loosens a gate (never `assistant.permissions`, `computer.level`,
  `blockedApps`, the safety switches or any trust grant); informational cards (heads-ups, the briefing) never delay
  a question that needs an answer; the to-do window is kept out of every screen capture.
- **The phone** is not part of this: the plugin leaves these parts off there.

## The network

- The local API binds to `127.0.0.1` only.
- The device link binds only to the PC's addresses on networks Windows marks as private, uses TLS 1.3 with the
  hub's own certificate, and is closed when no device is paired. Windows Firewall gets one inbound rule for the
  core's program, private networks only, added with the owner's consent the first time a device is paired.
- A device proves itself with its token after the TLS session is up. Five wrong tokens from an address close the
  door to it for ten minutes.
- The Alexa route is its own listener that knows one path. It accepts only requests that pass Amazon's signature
  check, carry the configured skill id, and are less than 150 seconds old. The tunnel is given only that listener.
- The dashboard's content security policy allows `'self'` and the core's local address. Nothing else.
- Away from home, the phone does not reach the hub. A private overlay network is an owner's choice in
  `11-open-decisions.md`.

## The dashboard itself

- Opening the dashboard shows everything, so the owner can set a lock: after a chosen idle time, the window asks
  for Windows Hello or a PIN before it shows anything. Off by default on a PC only the owner uses.
- Message previews on the Home board can be blurred until hovered ("privacy mode"), for when someone else can see the screen.

## Keeping the repository clean

- `.gitignore` covers secrets, the owner's setup, collected data, logs and build output. Read it before adding a
  new kind of file.
- Test data is made up: names from a fixed list in `tools/seed.mjs`, numbers in the `+1 555 01xx` range,
  addresses at `example.com`.
- Before a phase is handed to the owner, run a search of the tracked files for the things that must not be there
  (mail addresses that are not `example.com`, long digit runs, `token`, `password`, `secret`, private-key
  headers), and look at every hit.
- The owner's real device names, addresses and account names, when needed during development, go in `local/`.

## What the builder must prove with tests

1. An agent token cannot reach a person-only route: grants, approvals, pairing, removal, settings, deletion, resume.
2. An `important` action never runs without an approval, with the grant on or off.
3. An approval cannot be answered with the agent token, a device token, or no key.
4. After Stop Mini, every agent and voice request is refused until a person resumes.
5. A device token gets only that device's routes, and stops working when the device is removed.
6. A wrong or stale Alexa signature is refused.
7. The audit chain breaks visibly when a row is changed by hand.
8. No log line contains a message body, a mail body, a token or a full number, across the whole test run.
9. The device link refuses a client that does not present a valid token, and the phone app refuses a hub whose
   certificate is not the pinned one.
10. On the phone, the accessibility service will not act on the phone app's own windows.
11. A call marked as a voice turn cannot read private event types with `voice.alexa.private` off, cannot run an
    action that is not ticked safe by voice, and never creates an approval.
12. Grants are per device: turning a scope on for one phone or one mail account does not open another.
13. A command from the hub is refused by the phone when its "From my PC" switch is off, whoever started it.
