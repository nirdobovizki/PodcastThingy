# Podcast Thingy - Spec

Oct 28, 2026 · @Nir Dobovizki

## Overview

Podcast Thingy is an Android podcast app built around one primary use case: listening while driving. Playback lives in Android Auto; subscription and download management live on the phone.

- **Android Auto**: playback-focused. Limited to Android Auto's media template (browsable lists + playback controls). No voice control (Google Assistant) in scope.
- **Phone**: full-featured. Subscriptions, episode browsing, downloads, queue management, settings, backup/restore. Can also be used standalone without a car.
- **No server-side component.** All data is local to the device. Sharing a backup or OPML file between devices is done via Android's standard share/receive mechanisms (email, messaging apps), not a hosted service.

**Graphic design:** [Podcast Thingy design canvas](https://claude.ai/artifact/5UbmF3QGHgKpq1CTTcnbKX) — interactive mockups of every phone screen, the widget, the banners and the empty/error states. See Visual design below for the artboard list.

## Screen: Player

Main screen. Available on both phone and Android Auto, with different control sets.

**Top button bar (phone-only):** a bar at the top of the screen with an icon on the leading end that navigates to Podcasts, and on the trailing end icons for Download now, Queue and Settings. Not applicable to Android Auto, which has no equivalent chrome in its media template.

**Shown on both:**

- Podcast name, episode name, cover image
- Prev / next episode (see Queue for exactly how each changes the queue). "Next" plays the second episode in the queue, leaving the current one in the queue (not marked played). "Prev" goes back to the previously played episode
- Skip forward 30s / skip backward 10s (each independently configurable; a headset's or media keys' fast forward and rewind skip by the same amounts). Skipping forward past the end of the episode counts as playing it to the end; skipping backward past its beginning plays it from the start
- Progress bar showing episode length and time remaining
- Playback speed control — a single button that cycles through a fixed list: 1×, 1.5×, 2×, 2.5×, 3×. Speed is global, not per podcast
- "Not interested" button (removes the episode from the queue and marks it as played)

**Phone-only additions:**

- Scrubbing by dragging the progress bar directly
- Full-size artwork view
- Visible current playback-speed value/indicator

**Explicitly excluded from phone player:** show notes/description, volume control.

**Android Auto constraints:**

- Android Auto uses a fixed media template (standard playback controls + a limited number of custom action icons). Skip-forward, skip-backward, speed control, and "not interested" are all custom actions — four in total, competing for a small number of icon slots (typically \~3-4 depending on head unit/screen size); some may end up in an overflow menu or be unavailable depending on the car.
- The custom actions' order is set by the Android Auto priority setting, since some head units show only 3 of them; the ones first in the order get a direct icon:
  - Speed (the default): playback speed, skip backward, skip forward, not interested.
  - Skip: not interested, skip backward, playback speed, skip forward.
- Cover image, title/subtitle, and the progress/seek bar are natively supported by the Android Auto media template.
- Playback speed has no native widget in Android Auto; it will be one custom action that cycles through preset speeds. Its icon shows the current speed ("1x", "1.5x", ...).

**Playback behavior:**

- When the phone connects to Android Auto, the Player's episode is loaded where it stopped, so the car shows it. Whether it starts playing is up to Android Auto; the app neither starts nor pauses playback when the car connects.
- Playback pauses automatically on an incoming phone call.
- No other auto-play behavior (no voice control, no Assistant integration).
- Volume normalization plays all podcasts at a consistent loudness; controlled by the Normalize volume setting (on by default) (implementation approach TBD — see Open Questions)

**Navigation (phone-only):**

- The Player is the main screen; other screens return to it via the back control, except Search and Episode List, where back goes to Podcasts instead.
- Starting playback from the Queue (tapping an episode) begins playback immediately but stays on the Queue screen — it does not jump to the Player.
- A persistent mini player is shown on all phone screens (except the Player itself): current episode, play/pause. Tapping it opens the full Player screen.

## Home screen widget (phone-only)

A 4x1 Android home screen widget mirroring the current episode.

- Cover image, podcast name, episode name (name cropped/truncated to fit the widget's width).
- Play/pause control. The play/pause button is also the episode's progress bar: a black circle with a thin accent border, and a thick accent arc for the part played, starting at the top and going clockwise.
- "Not interested" button, on the right (same effect as the Player's).
- Skip to next / previous episode (same semantics as the player: moves through the queue, does not use the skip-forward/skip-backward seek amounts).
- Not applicable to Android Auto — this is an Android home screen feature, unrelated to the car.
- Tapping the widget's cover/text area opens the app directly to the Player screen.
- Empty state (no current/last-played episode, e.g. fresh install): cover image shows as a black box, name/episode text fields are empty.

## Screen: Queue

Shows all downloaded episodes in playback order. Available on both phone and Android Auto (read-only list in Auto; tap an item to jump to it).

**Ordering rules:**

The app keeps the queue in order, and the last 3 played episodes (the played list), across restarts. The first episode in the queue is always the current episode.

Recalculation — only when new episodes download (nightly, Download now, from the Episode List or Search, or restoring a backup). The current episode stays first; the rest is put in order by these rules:

- Base order: oldest to newest.
- Same-podcast spacing: if two episodes from the same podcast would appear within 3 (configurable) slots of each other, the newer one is pushed down to create that spacing, so each podcast's episodes stay oldest first. The current episode counts for spacing. With only 3 podcasts remaining, this naturally alternates 1-2-3-1-2-3; with 2, it alternates 1-2-1-2; with 1, episodes from it just sit together.

Otherwise the queue changes only as follows; nothing else moves:

- **Played to the end, or "not interested":** the episode is marked as played, leaves the queue and is added to the end of the played list. The new first episode in the queue plays; if the queue is now empty, the empty queue shows.
- **Next:** the current episode is pushed down 3 (configurable) places in the queue (to the end if the queue is shorter) and added to the end of the played list, and the new first episode plays. With only one episode in the queue, Next does nothing.
- So Next, "not interested" and playing to the end always play the episode that was second in the queue.
- **Previous:** episodes no longer on the device (and the current episode) are first dropped from the played list; if it is then empty, Previous does nothing. Otherwise the last episode in the played list leaves the list and becomes the first in the queue (moving from where it was if it is still queued; marked as not played if it was played). It plays from where it stopped, or from the beginning if it was played to the end. The episode that was playing becomes second.
- **Playing a chosen episode** (tapping it in the Queue or Android Auto, or Play on the Episode List): the episode becomes the first in the queue (moving from where it was, or, if it was not queued, inserted at the top so everything moves down one place). The episode that was playing becomes second and is added to the end of the played list.
- **Mark as not played** (Episode List): the episode is added at the end of the queue.
- **Delete** (Queue), **skip** (Episode List), **skip all** (Podcasts), unsubscribing, or a missing file: the episodes leave the queue.
- Adding to the played list moves an episode already in it to the end. When the list grows beyond 3, its oldest episode is dropped.

**Actions:**

- Delete (same effect as "not interested": removes from queue, marks as played) — **phone-only**. Not available in Android Auto.
- Delete shows an Undo option (snackbar) for a few seconds; undo restores the episode to its previous position and unmarks it as played.
- Header: back, title, and a Download now button (same manual download as on the Player).

**Android Auto constraints:**

- The automatically-ordered list itself renders fine as a standard browsable list; tapping an item to jump to it is supported. A partly played episode's row shows how far it was played, as of when the list was last sent to the car.
- The queue view on the Android Auto playing screen shows the same whole queue, the current episode first; tapping an episode there plays it too.
- No manual drag-to-reorder or swipe gestures — Android Auto list items only support tap-to-select plus, at most, one secondary action icon per row.
- Visual richness is limited to icon + title + subtitle per row; there's no way to visually explain *why* an episode was reordered (e.g., pushed down for spacing or by Next) — Auto just shows the final order.

## Screen: Podcasts (phone-only)

Lists all subscribed podcasts: name, cover image, date of latest episode.

**Actions:**

- "+" to subscribe to a new podcast — opens a podcast search/discovery screen (see Search / Discovery) and an OPML import path (see Backup / OPML). Both result in the same outcome, including the initial auto-download of the latest episodes.
- Unsubscribe from a podcast — deletes all of that podcast's downloaded episodes.
- Skip all currently queued episodes from a podcast (same effect as "not interested," applied in bulk). Requires confirmation.
- Per-podcast error indicators: shown when the RSS feed fails to update or an episode download fails (see Downloads section).
- Unsubscribe requires confirmation (a dialog naming the podcast and stating that its downloaded episodes will be deleted).
- Tapping a podcast opens its Episode List.
- Header: back, title, Download now, and "+".

## Screen: Search / Discovery (phone-only)

Opened from the "+" on the Podcasts screen. Used to find and subscribe to new podcasts.

- Search field at the top; searches by podcast name/keyword using the iTunes Search API.
- Results list: cover image, podcast name, publisher/author, short description snippet.
- Tapping a result opens a podcast detail view: full description, episode list (titles + dates), and a Subscribe button.
- Subscribing here follows the same rule as everywhere else: the 5 (configurable) latest episodes are auto-downloaded, and the podcast then appears in Podcasts.
- For a podcast already subscribed to, the button shows "Subscribed" and does nothing (unsubscribing is only done from the Podcasts screen).
- Individual episodes in the detail view can be downloaded without subscribing. They join the queue using the normal ordering rules.

## Screen: Episode List (phone-only)

Opened by tapping a podcast on the Podcasts screen. Shows all episodes of that podcast, including played episodes that are no longer on the device.

**Actions:**

- Play an episode that is on the device: it starts playing and becomes the current episode, staying on the Episode List (like playing from the Queue). A played episode is marked as not played first, so it joins the queue.
- Mark a played episode that is on the device as not played.
- Skip an unplayed episode that is on the device: it is marked as played and leaves the queue (same as deleting it from the Queue).
- Download an episode that isn't currently downloaded. Primary use case: downloading older episodes not covered by the automatic nightly download. Episodes not on the device show only the download action, and downloading marks the episode as not played.
- Manually downloaded episodes are inserted into the queue using the normal automatic ordering rules (see Queue).

## Screen: Settings (phone-only)

Contains all configurable values plus OPML import/export.

| Setting | Default |
| --- | --- |
| Skip forward amount | 30s |
| Skip backward amount | 10s |
| Queue same-podcast spacing | 3 slots |
| Skipped-episode push-down distance | 3 places |
| Nightly download time | 2:00 AM |
| Download only on Wi-Fi | On |
| Episodes downloaded when subscribing to a new podcast | 5 latest |
| Maximum age of episodes downloaded when subscribing | 6 months |
| Number of played episodes kept before deletion | 10 |
| Minimum free storage before deleting old episodes to make room | 5 GB |
| Normalize volume | On |
| Android Auto priority (hint: "Some head units show only 3 buttons"): Speed or Skip — the order of the Android Auto custom actions (see Player) | Speed |

**Other settings-screen features:**

- OPML import and export.
- Backup / restore (see Backup / OPML section).

## Background behavior: downloads & storage (phone-only)

**Scheduled downloads:**

- Runs nightly at a configurable time (default 2:00 AM).
- Only runs on Wi-Fi by default (configurable). If it isn't on Wi-Fi at that time, that night is skipped; it doesn't run later when Wi-Fi comes back. If Wi-Fi is lost while it runs, it stops there instead of going on over mobile data, and what's left downloads with the next run.
- RSS feeds are checked for new episodes only during this nightly job, or when the user manually requests a download check — not continuously.
- A new episode found in a feed downloads only if it was published after the newest episode the podcast already had (or has no date), so a feed that lists its old episodes again as new ones (after moving to another host) doesn't download them all.
- A download the system stops part way keeps what it has, and the next run goes on from there when the server can send the rest of the same file.
- On completion, the queue is refreshed.

**New subscriptions:**

- The 5 (configurable) latest episodes are downloaded automatically, except episodes published more than 6 months (configurable) ago; episodes without a date are not left out. Older episodes start as not played and can be downloaded manually from the Episode List screen.
- Subscribing via search and via OPML import produce the same result, including this initial auto-download.

**Manual download:**

- User can trigger a download check immediately with the Download now button (Player top bar, Queue and Podcasts headers). If not on Wi-Fi, the app warns before proceeding.
- Subscribing from Search, downloading an episode (Episode List, Search) and "Download again" warn the same way when not on Wi-Fi.
- While the app is open and a download is in progress, a progress banner is shown: on the Player at the top, below the button bar, over the top of the cover; on other screens at the bottom, above the mini player.
- The banner reads "Updating feed X of Y" with the podcast name below it while feeds are checked (only during a full download), or "Downloading X of Y · Podcast" with the episode name below it while episodes download; then the progress bar, then the percentage and a Cancel link. Right after each episode downloads, its volume is measured for normalization (from its first 3 minutes); meanwhile the bar moves without a percentage.
- Cancel asks "Do you want to cancel all downloads?"; confirming stops all downloads immediately, deletes the partly downloaded episode and clears every pending download.
- A full download updates all feeds first, then downloads the episodes. If it then finds nothing to download, the banner reads "No new episodes" ("Download error" if no feed could be updated), with a blank second line, the bar and percentage at 100% and a Close link in place of Cancel; Close hides the banner, and it hides itself after 5 seconds.

**Storage management:**

- The last 10 (configurable) played episodes are retained; older played episodes are deleted automatically, ordered by playback time (not episode publish date).
- Before downloading new episodes, if free storage is under 5GB (configurable), old played episodes are deleted to free space first.
- If free storage is still under 5GB and there are no more played episodes eligible for deletion, new downloads are skipped until the user frees space manually.

**Covers:**

- An episode with its own cover in the feed shows that cover; others show their podcast's cover.
- Covers are saved on the device: a podcast's when subscribing, an episode's when the episode downloads. An episode's saved cover is deleted with the episode.
- A podcast's saved cover is refreshed when feeds are updated and, in the background, when its Episode List opens; the previous cover shows until the new one is saved, with no indication in the UI.
- Where there is no cover (none set, not saved, or it can't be loaded), a generic cover shows: a microphone on a dark square.

**Error handling:**

- Download failures (RSS fetch or episode file) are retried the next day, not immediately.
- RSS feed failures and episode download failures are indicated per-podcast on the Podcasts screen.
- If last night's download was skipped (e.g., no Wi-Fi), stopped because Wi-Fi was lost, or had errors (any episode failed to download, or every feed failed to update), a dismissible error banner (X button) explains it. Error banners appear only on the Player (top, below the button bar, over the cover), never on other screens. A download in progress automatically dismisses any previous error banner.

## Backup / restore & OPML

Everything in the app is local-only — no server-side component at all.

**Backup / restore contains:**

- All settings.
- The last downloaded episode reference from every subscribed podcast (not full playback history for older episodes).
- The list of currently downloaded podcasts/episodes — restoring re-downloads these rather than storing the files themselves.

**OPML:**

- Import and export of the subscription list, separate from the backup/restore flow (OPML only covers subscriptions, not settings or downloaded state).
- Importing via OPML and subscribing via search both lead to the same result, including the initial auto-download of latest episodes.

**Sharing:**

- Both backup files and OPML files should be shareable via Android's standard share sheet, and importable by opening/receiving them from email or messaging apps.

## Onboarding & empty/error states

**First run:**

- On startup, the app requests all missing permissions it needs (notifications, storage, Bluetooth for Android Auto, etc.).
- If there are no subscriptions yet, the app offers to either subscribe to a new podcast (search screen) or import an OPML file. A secondary "Restore from backup" option is also offered, for moving to a new phone.

**Empty states:**

- If there are no downloaded episodes, this is indicated clearly in the UI (e.g., empty queue/player state).
- Missing episode file (detected while it is in the player): the player shows an error with two actions, "Download again" (manual re-download) and "Next episode". The file is never re-downloaded automatically. If detected while the episode is only in the queue, it is removed from the queue.
- While connected to Android Auto, where those actions can't be used, an episode asked to play whose file is missing or can't be read is skipped like Next. If the next one can't be played either, playback stops there.

## Visual design

The mockups are on the [design canvas](https://claude.ai/artifact/5UbmF3QGHgKpq1CTTcnbKX). Where the canvas and this spec disagree, this spec wins.

| Spec section | Artboard on the canvas |
| --- | --- |
| Screen: Player | Player |
| Screen: Queue | Queue; Queue - empty |
| Screen: Podcasts | Podcasts |
| Screen: Search / Discovery | Search (results and podcast detail) |
| Screen: Episode List | Episode List |
| Screen: Settings | Settings |
| Home screen widget | Home screen widget (playing and empty) |
| Download progress and error banners | Banners |
| First run | First run |
| Missing episode file | Player - missing file |

**Look**

- Dark theme throughout: background #121217, surfaces #1C1C22, primary text #F5F5F2, secondary text #9A9AA5.
- One accent color, orange #FF6B35, for the play button, progress, toggles and primary actions. Red #F06B5F for destructive actions and errors; amber #F5C64B for the download error banners.
- Sans-serif type (Inter, falling back to the system font).
- Every touch target is at least 48dp; all text meets 4.5:1 contrast.

**Icons**

- Podcasts: a 2×2 grid. Download now: a down arrow over a line. Settings: a gear.
- Queue: a 5-bar list with the number of queued episodes on top, left-aligned, in a black box that starts just below the top bar, runs to the bottom of the icon and cuts the bars; the number is almost the full height of the box.
- Not interested (Player) and delete (Queue) use the same `>>|` icon.

**Layout details**

- Player: everything below the cover is aligned to the bottom, just above the Android navigation buttons. The cover is centered in the remaining space, square, as large as fits with about 16px margins.
- Mini player: cover thumbnail, episode name, podcast name and a play/pause button.
- Queue: the now-playing row has an accent-colored left edge and a "Now Playing" label.
- Episode List: "Played" and "On device" tags on each episode; played titles are dimmed.
- Search: subscribed podcasts show a check mark in the results; downloaded episodes show a check mark in the podcast detail view.
- Settings are grouped as Playback, Queue, Downloads, Storage, Subscriptions (OPML) and Backup.

## Open questions / deferred decisions

- [x] Android Auto custom-action icon allocation (skip-forward, skip-backward, speed, not-interested) — priority order for direct icon vs. overflow. Decided: configurable with the Android Auto priority setting.
- [ ] Reconsider where "Mark as not played" (Episode List) puts the episode in the queue — for now, at the end.
- [ ] Volume normalization implementation approach (e.g., per-episode loudness analysis at download time vs. real-time dynamic normalization) — a technical design decision, not a spec/UI one.
