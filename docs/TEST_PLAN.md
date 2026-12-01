# MINDROID AI: Device test pass (1.0.0-rc1)

Do this on **both phones**: the Redmi Note 13 5G and the Redmi Note 8 Pro. Tick each line ✅ or ❌. For any ❌, write one line about what happened.

If the app ever closes by itself, open **Settings → Problem report**, tap it to copy the report and send it along with your notes. The report contains technical details only, never your chats.

Note each phone's Android version (**Settings → About phone**): ____ / ____

## 1. Install and update
- [ ] The RC installs over the previous MINDROID build without losing chats or models.
- [ ] Home opens; the orb animates; Settings shows version **1.0.0-rc1**.

## 2. Models
- [ ] Qwen3.5 0.8B shows **In use** (or downloads, verifies and installs).
- [ ] Optional: Qwen3.5 2B downloads and **Use** switches to it.
- [ ] Optional: **Screen reading** (vision) add-on downloads.
- [ ] **Speed test → Run speed test** finishes. Record the results:

| Phone | Model | Reading (tokens/s) | Writing (tokens/s) | Memory | Heat |
|---|---|---|---|---|---|
| Note 13 5G | 0.8B | | | | |
| Note 13 5G | 2B | | | | |
| Note 8 Pro | 0.8B | | | | |
| Note 8 Pro | 2B | | | | |

## 3. Chat
- [ ] "Hello, who are you?" gets a sensible reply.
- [ ] A second question in the same chat follows on from the first.
- [ ] **Stop** while a long answer is being written stops it.
- [ ] With **Settings → Save conversation history** off, a new chat disappears after closing it.

## 4. Voice
- [ ] Tap the orb on Home and speak: the words appear and a chat starts.
- [ ] **Settings → Speak replies** on: the answer is read aloud.

## 5. Phone commands
- [ ] "set an alarm for 7 am" → the alarm appears in the Clock app.
- [ ] "set a timer for 1 minute" → a timer starts.
- [ ] "turn on the flashlight", then "turn off the flashlight".
- [ ] "open YouTube" → YouTube opens.
- [ ] "open wifi settings" → the Wi-Fi settings page opens.

## 6. Screen understanding
- [ ] **Settings → Screen understanding** explains, then opens Android settings; switching on **MINDROID screen reading** works.
- [ ] In another app, press the **accessibility button**: MINDROID opens and describes the screen.
- [ ] On a login screen, the password is **not** shown anywhere.

## 7. Acting on the screen
- [ ] **Settings → Act on screen** explains, then switches on.
- [ ] In a screen chat, "tap search" shows a confirmation; **Do it** taps the right button.
- [ ] "type hello in the search box" types into the right field.
- [ ] "scroll down" and "go back" work.
- [ ] **Cancel** leaves the app untouched.

## 8. Multi-step tasks
- [ ] "open YouTube and search lofi music" → **Start** → each step shows ✓, and it finishes or stops with a clear reason.
- [ ] A task reaching a **Send** button stops and asks first; **Stop task** stops it without sending.
- [ ] Pressing the **accessibility button** during a task stops it.
- [ ] The **Activity** tab lists the commands and tasks with their steps.

## 9. Floating orb
- [ ] **Settings → Floating assistant** explains, then the orb appears over other apps.
- [ ] Dragging the orb works, and it settles at the edge.
- [ ] Tap → **What's on my screen?** answers about the app underneath.
- [ ] Typing a question in the panel works (the keyboard appears).
- [ ] Tapping outside the panel closes it.
- [ ] Switching screen reading off removes the orb.

## 10. Offline check (important)
After models are downloaded:
- [ ] Turn on **Aeroplane mode** (Wi-Fi and mobile data off).
- [ ] Chat, voice, commands, screen reading, actions, tasks and the orb **all still work**.
- [ ] **Settings → Privacy dashboard** network figure doesn't grow while using MINDROID.

## 11. Battery and heat (optional)
- [ ] With the orb on and screen reading on, battery use over 1 hour of normal phone use looks normal (**Settings → Battery** shows MINDROID's share): ____%
- [ ] After 5 minutes of chatting, the speed test **Heat** shows: ____

When this is done, send the results and any problem reports. Fixes come next. Then, once you have created your signing key (see the README), the signed **1.0.0** release APK is built.
