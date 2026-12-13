# 7. QA guide

This guide is for the QA team. No code knowledge needed.

## What is Loupe?

A helper tool that only exists in **testing builds** (not in the Play Store app). With Loupe you can:
- report a bug with full evidence in **one tap**,
- see what the app sends to the server and what comes back,
- create hard-to-reach conditions (no internet, server errors, slow network) **without a developer's help**,
- change testing-only settings (server, feature flags, accounts).

## Opening Loupe

| How | When to use it |
|---|---|
| **Tap the round bubble** at the edge of the screen | Most of the time |
| **The "Loupe" icon** in the app list | When the app isn't open yet |
| **The "Loupe" notification** in the notification shade | When the bubble is hidden |
| **Shake the phone** | When you only have one hand free |

You can **drag** the bubble anywhere if it covers a button. Its position is remembered.

**Bubble colours:**
- 🟣 Purple: normal
- 🟠 Orange: the network simulator is on (remember to turn it off)
- 🔴 Red with a white square: recording the screen (tap to stop)
- A red number in the corner: failed requests or crashes you haven't looked at yet

## Reporting a bug (the main flow)

1. On the screen with the problem, **long-press the bubble** (about 1 second).
2. The screen is captured. **Draw on / circle** the wrong part with your finger.
3. Tap **Save and report a bug**.
4. Fill in the **Title** (required) and pick a **Severity**.
5. Check **Steps to reproduce**. They're already filled in from what you tapped; tidy them up if needed.
6. Fill in **Expected result** and **Actual result**.
7. Tap **Share report**, then pick Slack, Gmail, Drive or another destination.

The ZIP you send already contains the screenshot, logs, network data, phone info and testing configuration. Developers won't need to ask "which phone? which version? which server?".

**Tip:** for bugs that need several steps or involve animation, start **Record screen** in Loupe first, then tap the red bubble when you're done.

## After the app crashes

Open the app again. You'll see a notification and a red **"The app crashed in the last session"** banner. Tap **Report bug**. All the crash details are filled in; just add a title (optional) and share.

## Looking at server requests

**Loupe › Network** (or the *Network* card).
- Red/orange means failed. Use the **Failed** filter.
- Tap a row to see its details. The **Response** tab shows the server's answer.
- **⋮ › Copy as cURL**, then paste it into the ticket. Developers can replay exactly the same request.

## Testing hard conditions (Network simulator)

**Loupe › Network simulator**

| What you want to test | Do this |
|---|---|
| No internet | Turn on **Offline mode** |
| Slow internet | **Slow network (+3 s)** preset |
| Patchy internet | **Flaky (30% fail)** preset |
| Server error / maintenance | Create a **mock** with status 500/503 |
| Login session expired | Mock 401, or **Developer panel › Expire access token** (if provided) |
| Empty data | Mock 200 with body `{"items":[]}` (ask a developer for an example body) |

Creating a mock from a real request:
1. Open **Network** and tap the request you want to change.
2. **⋮ › Mock this response…**
3. Pick a new status code (for example **500**) or edit the body.
4. **Save and enable**.
5. Repeat the action in the app. It now receives the fake answer.

⚠️ While the simulator is on, the bubble is **orange**. When you're done, open Loupe and tap **Turn off** in the orange banner. These settings **stay on after the app is closed**. Turn off keeps your mocks (disabled), so you can switch them back on later.

## Developer panel

**Loupe › Developer panel** contains settings the developers prepared, for example switching servers (Production/Staging), feature flags, or logging in as a specific user.

If you see **"applies after a restart"**, tap **Restart now**.

The ⟳ button in the top-right corner resets every setting to its default.

## Tools

| Tool | What it's for |
|---|---|
| Grid overlay | Checking alignment and spacing |
| Slow animations (5×) | Seeing animations clearly |
| Hide the Loupe bubble | Taking "clean" screenshots for design or marketing |
| Dark mode (this app only) | Testing the dark theme without changing the phone setting |
| App settings / App language / Developer options | Shortcuts to Android settings |
| Restart the app | Close and reopen cleanly |
| Clear Loupe data | Deletes Loupe's records (not the app's data) |
| Clear ALL app data | Like a reinstall: logs you out and deletes all data |

## App & device info

Tap **Copy all** and paste it into the ticket when asked for the app version, phone model or Android version.

## Checklist before sending a bug

- [ ] The title says **what** is wrong, not just "error".
- [ ] There's a circled screenshot or a recording.
- [ ] The steps to reproduce make sense (remove irrelevant steps).
- [ ] Expected and actual are filled in.
- [ ] The network simulator is **off**, unless the bug is about network conditions (say so in the description).

## Common QA questions

**The bubble doesn't appear.** It may have been hidden in Tools. Open Loupe from the icon or notification, or restart the app. If it's still missing, you're probably on a **release build**, which doesn't contain Loupe.

**There's no Loupe notification.** Open Loupe and tap **Allow** on the "Allow notifications" banner.

**A request doesn't show up in Network.** It was probably made through a path that doesn't have Loupe installed. Report it to a developer.

**Does Loupe send data anywhere?** No. Everything stays on the phone until **you** tap Share.
