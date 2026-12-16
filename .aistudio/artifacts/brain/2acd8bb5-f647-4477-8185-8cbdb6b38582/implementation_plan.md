# Max — Futuristic Voice & Tool-Calling Android AI Assistant

Max is a sleek, sci-fi HUD personal AI assistant for Android built with Jetpack Compose and Material 3. It pairs an animated reactive voice orb, bilingual English/Hindi speech pipeline, and a continuous `"Max"` background wake-word service with Gemini Function Calling for real Android device actions and persistent Room memory.

## User Review & Critical Decisions

> [!IMPORTANT]
> **Confirmed Choices from Clarification**
> - **AI Brain & Authentication**: Zero-config **Firebase AI Logic** (`gemini-4-hydrogen` with automatic `gemini-3.5-flash-lite` failover) powers Max out of the box with no API key required, paired with an **optional** user-entered Gemini API key stored securely in `EncryptedSharedPreferences` inside Settings.
> - **Device Action Suite & Permissions**: Supports **Calls, Messages, Opening Apps, Web Search, and Alarms/Timers** via safe, Google Play-compliant pre-filled system Intents (`ACTION_DIAL`, `ACTION_SENDTO`, `SET_ALARM`, `ACTION_WEB_SEARCH`, and `<queries>`-declared app launching) with optional `READ_CONTACTS` lookup and graceful fallbacks.
> - **Bilingual Voice Control**: Quick **`EN / HI` toggle** directly on the HUD header switches `SpeechRecognizer` and `TextToSpeech` between English and Hindi, complemented by pitch and speed tuning in Settings.
> - **Wake-Word Activation**: Hearing `"Max"` (case-insensitive, no `"Hey"` required) in the background Foreground Service **immediately brings up the Max HUD screen and speaks a live voice acknowledgement** before listening for your command.

> [!NOTE]
> **Provisioning & Runtime Permissions**
> - When implementation begins, Firebase AI Logic & App Check will be provisioned via the interactive Firebase setup consent dialog so `Firebase.ai` works without HTTP 403 errors.
> - On first launch, Max will guide you cleanly through runtime permissions for Microphone (`RECORD_AUDIO`), Notifications (`POST_NOTIFICATIONS` on Android 13+), and optional Contacts (`READ_CONTACTS`).

---

## 1. Overview & Core Concept

- **What It Does**: Max acts as an always-ready personal AI copilot. Users can speak hands-free via the `"Max"` wake word, tap the central reactive orb, or type commands in the HUD. Max intelligently decides—via Gemini structured Function Calling—whether to answer questions conversationally or execute Android actions (calling/messaging contacts, launching apps, searching the web, setting alarms/timers) while remembering conversation history and user preferences locally across sessions.
- **Target Persona**: Mobile power users and bilingual English/Hindi speakers who want a fast, sci-fi-inspired, hands-free assistant with transparent action cards and private on-device memory.
- **Key Value**: Combines instant zero-config cloud intelligence, bilingual voice interaction, safe system-level actions, and durable local memory inside a cohesive, lag-free Compose HUD.

---

## 2. User Experience & Visual Design

### Key User Flows
1. **First-Launch & Permissions Onboarding**: App opens to the dark HUD with a compact status pill if Microphone or Notification permissions are still needed, allowing one-tap authorization without blocking text chat.
2. **Active HUD Conversation (Voice or Text)**:
   - Tap the **central waveform orb** or **manual mic button** to enter `Listening` state; live speech partial transcripts stream directly beneath the orb.
   - Or type a prompt in the bottom command bar and send.
   - During AI reasoning (`Thinking`), the orb shifts to a sweeping orbital arc; if Gemini invokes a device tool, a **Tool Action Telemetry Card** renders in the feed (showing extracted arguments like contact, message, app, or alarm time and execution status).
   - Max enters `Speaking` state, driving real-time harmonic waveform pulses synced with `TextToSpeech` playback.
3. **Background `"Max"` Wake-Word Loop**:
   - Enabling **Wake-Word Sentry** starts a `microphone` Foreground Service displaying `"Max is listening..."`.
   - When the continuous recognizer detects `"max"`, it chimes/speaks a crisp greeting, launches/brings forward the HUD activity in active command-listening mode, and immediately captures the user's request.
4. **Settings & Memory Management**:
   - Slide/navigate to Settings to toggle Wake-Word Sentry, adjust TTS pitch and speech rate with a live voice test button, manage or clear saved Room preferences/history, and optionally store a personal Gemini API key inside `EncryptedSharedPreferences`.

### Visual Identity & Theme
- **Aesthetic Direction**: *Tactical Sci-Fi HUD* — high-contrast dark telemetry aesthetic with crisp cyan edge glows, subtle radial grid depth, and disciplined minimalism so the central orb commands focus.
- **Color Palette & Mood**:
  - Background Canvas: Deep Obsidian Navy (`#05080F`) with subtle radial vignette (`#091224`)
  - Elevated HUD Surfaces: Translucent Slate Navy (`#0D1628`) with crisp `1.dp` cyan hairline borders (`#00E5FF` at 22%–45% alpha)
  - Primary Accent: Electric Cyan (`#00E5FF`) for active rings, orb core, mic controls, and focus states
  - Secondary / State Accents: Teal Pulse (`#1DE9B6`) for successful tool execution, Amber Telemetry (`#FFB300`) for thinking/tool dispatch, Coral Alert (`#FF5252`) for errors/denied permissions
  - Typography Ink: Crisp Ice White (`#E8F4FA`) for primary text and Muted Steel (`#7E9BB5`) for timestamps and metadata
- **Typography & Hierarchy**: Custom Google Fonts bundled locally in `res/font/` — geometric sci-fi display (`Orbitron` / `Space Grotesk`) for `"MAX"` HUD branding and state badges, paired with clean high-legibility `Plus Jakarta Sans` for chat bubbles and `JetBrains Mono` for tool parameters and telemetry indicators.
- **Component Styling & Layout**:
  - Edge-to-edge `Scaffold` respecting `WindowInsets.safeDrawing` and `imePadding()` so the text input bar rises smoothly above the soft keyboard.
  - Top HUD Bar: `"MAX"` emblem + active status pill (`IDLE` / `LISTENING` / `THINKING` / `SPEAKING`), Wake-Word Sentry indicator, quick `EN / HI` language pill, and Settings icon button (all `>= 48.dp` touch targets).
  - Centerpiece Reactive Orb (`Canvas` + Compose `Animatable`): Concentric rotating HUD reticles, reactive radial glow, and dynamic multi-bar/wave ring modulated by real `SpeechRecognizer` RMS dB input and `TextToSpeech` cadence.
  - Scrollable Chat & Action Feed (`LazyColumn`): Compact user/assistant cards, structured tool-execution chips, and clear empty-state quick-prompt chips (e.g., *"Set alarm for 7 AM"*, *"Explain quantum entanglement"*, *"Open YouTube"*).

---

## 3. Key Product Decisions & Trade-Offs

- **Hybrid Gemini Engine (Firebase AI Logic Default + Optional Encrypted Key Override)**
  - *Chosen Approach*: Route requests through `Firebase.ai` (`gemini-4-hydrogen` with `ThinkingLevel.LOW` and automatic `gemini-3.5-flash-lite` failover) by default, while allowing users who enter a custom key in `EncryptedSharedPreferences` and toggle "Use Custom API Key" in Settings to route via a direct OkHttp/Moshi Gemini REST client supporting identical tool declarations.
  - *Why*: Guarantees instant zero-config functionality out of the box via App Check while honoring the Settings requirement for secure user-managed API keys.
  - *Alternatives Considered*: API-key-only (forces manual setup before first use) or Firebase-only (omits the requested encrypted key workflow).

- **Safe Pre-Filled Intents vs. Invasive Telecom/SMS Permissions**
  - *Chosen Approach*: Use `ACTION_DIAL`, `ACTION_SENDTO`, `AlarmClock.ACTION_SET_ALARM`, `Intent.ACTION_WEB_SEARCH`, and `<queries>`-scoped app launching, paired with optional `READ_CONTACTS` name-to-number resolution.
  - *Why*: Complies strictly with Google Play Developer Policy, avoids restricted `CALL_PHONE` / `SEND_SMS` / `QUERY_ALL_PACKAGES` rejections, and prevents unintended calls or texts from voice misrecognition.

- **Single-Stream `SpeechRecognizer` Wake-Word Loop**
  - *Chosen Approach*: Run Android's `SpeechRecognizer` inside a `microphone` Foreground Service with muted/managed restart backoff and strict word-boundary matching for `"max"`, handing off cleanly to the HUD recognizer when triggered so two recognizers never fight over the microphone hardware.
  - *Why*: Native, zero-external-binary solution compatible with Google Play rules (no dynamic code loading) and works reliably across English and Hindi accents.

- **Local Room Memory (Messages + Extracted Preferences)**
  - *Chosen Approach*: Persist chat history (`MessageEntity`) and key-value user memory facts (`UserPreferenceEntity`, updated both via a Gemini `saveUserPreference` tool and Settings) in Room, injecting recent context and stored preferences into Gemini's `systemInstruction` on every turn.
  - *Why*: Fast, private, offline-capable cross-session memory that keeps Max personalized without forcing user sign-in.

---

## 4. Technical Architecture & Data Strategy

### Architecture & Component Diagram

```text
┌─────────────────────────────────────────────────────────────────────────┐
│                          Jetpack Compose UI                             │
│  ┌──────────────────────────────┐   ┌────────────────────────────────┐  │
│  │        MaxHudScreen          │   │        SettingsScreen          │  │
│  │ • Top HUD Bar (EN/HI, Sentry)│   │ • Encrypted API Key Storage    │  │
│  │ • Reactive Audio Waveform Orb│   │ • Custom Key / Firebase Toggle │  │
│  │ • Chat & Tool Action Feed    │   │ • TTS Pitch & Speed Sliders    │  │
│  │ • Mic Toggle + Input Bar     │   │ • Wake-Word & Memory Controls  │  │
│  └──────────────┬───────────────┘   └───────────────┬────────────────┘  │
└─────────────────┼───────────────────────────────────┼───────────────────┘
                  │ StateFlow<MaxUiState>             │
                  ▼                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                          MaxViewModel (MVVM)                            │
│  • Assistant State Machine (Idle / Listening / Thinking / Speaking)     │
│  • Bilingual EN/HI Toggle & Voice-Command Lifecycle                     │
│  • Wake-Word Event Receiver (Auto-Launch + Voice Ack + Listen)          │
└────────┬───────────────────────┬────────────────────────┬───────────────┘
         │                       │                        │
         ▼                       ▼                        ▼
┌─────────────────┐   ┌─────────────────────┐   ┌─────────────────────────┐
│  VoicePipeline  │   │   MaxBrainEngine    │   │   MaxMemoryRepository   │
│ • SpeechRecog.  │   │ • Firebase.ai       │   │ • Room Database         │
│   (EN / HI)     │   │   (4-Hydrogen +     │   │   - Chat Messages       │
│ • TextToSpeech  │   │    3.5-Flash-Lite)  │   │   - User Preferences    │
│   (Pitch/Rate)  │   │ • Optional REST Key │   │ • EncryptedSharedPrefs  │
│ • WakeWord FGS  │   │ • Tool Loop Handler │   │   (API Key + Settings)  │
└────────┬────────┘   └──────────┬──────────┘   └─────────────────────────┘
         │                       │
         │                       ▼
         │            ┌─────────────────────┐
         │            │ AndroidToolExecutor │
         │            │ • dialContact       │
         │            │ • sendMessage       │
         │            │ • openApp           │
         │            │ • webSearch         │
         │            │ • setAlarm / Timer  │
         │            │ • savePreference    │
         │            └─────────────────────┘
         │
         ▼
┌─────────────────────────────────────────────────────────────────────────┐
│             WakeWordForegroundService (type="microphone")               │
│  • Persistent Notification ("Max is listening...")                      │
│  • Continuous low-overhead listener matching standalone "max"           │
│  • Triggers HUD Activity launch + voice acknowledgement on match        │
└─────────────────────────────────────────────────────────────────────────┘
```

### Data Model & State
- **Room Database**:
  - `ConversationMessage`: `id`, `role` (`USER` / `ASSISTANT` / `TOOL`), `content`, `toolName` (nullable), `toolParamsJson` (nullable), `languageTag` (`en-IN` / `hi-IN`), `timestamp`.
  - `UserMemoryFact`: `key` (primary key, e.g., `user_name`, `preferred_language`, `favorite_music_app`), `value`, `updatedAt`.
- **Encrypted & App Preferences Store**:
  - `EncryptedSharedPreferences` (backed by Android Keystore `MasterKey` `AES256_GCM`) storing the optional custom Gemini API key.
  - Standard preferences storing `useCustomApiKey`, `ttsPitch`, `ttsSpeechRate`, `preferredLanguage` (`EN` / `HI`), and `wakeWordEnabled`.
- **Assistant UI State**:
  - `MaxOrbState` (`IDLE`, `LISTENING(rmsDb)`, `THINKING`, `SPEAKING`, `ERROR(message)`) driving real-time orb geometry, colors, and status pill.

### Interactive Component & State Mapping
- **Orb / Mic Button Tap**: Requests `RECORD_AUDIO` if needed, pauses Wake-Word Foreground Service mic ownership cleanly, starts `SpeechRecognizer` with the active `EN` or `HI` locale, streams RMS audio level into the orb, and submits final text to `MaxBrainEngine`.
- **Gemini Function Calling Loop**: `MaxBrainEngine` sends user input + Room history/preferences + declared `FunctionDeclaration` tools (`dial_contact`, `send_message`, `open_app`, `web_search`, `set_alarm`, `save_memory`). When Gemini returns `FunctionCallPart`, `AndroidToolExecutor` resolves contacts/packages, fires the Android Intent (or saves memory), records an action card in Room, and returns a `FunctionResponsePart` to Gemini so Max replies naturally by voice and text.
- **Wake-Word Service Handshake**: When `WakeWordForegroundService` detects `"max"`, it releases its recognizer immediately, emits a wake signal (and launches `MainActivity` with a wake-up extra if backgrounded), triggers Max's spoken acknowledgement (`"Yes, I'm listening"` / `"जी, बोलिए"`), and hands off directly to active command recognition.
- **Settings Screen**: Validates and saves/clears the optional Gemini API key in `EncryptedSharedPreferences`, previews TTS pitch/speed changes immediately, toggles background wake-word service start/stop, and lets the user inspect or delete stored Room memory items.
