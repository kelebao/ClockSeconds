# ClockSeconds Update Notes (v1.3.2 → v1.6.36)

> Version range: stable release v1.3.2 (versionCode 355) through the current vc616 / versionName 1.6.36.
> This document is self-contained: every change, fix and verification record in this range is collected version by version below, so no other file needs to be consulted.

## Current Build Information

| Item | Content |
| --- | --- |
| versionCode | 616 |
| versionName | 1.6.36 |
| modern API 102 | 1.6.36-api102 |
| Release signature SHA-256 | 2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e |
| Four-package gate | All four variants share the same versionCode and signature, and pass the i18n consistency check |
| Deliverable (modern debug) | ClockSeconds-vc616-1.6.36-test-api102.apk |
| Deliverable (modern release) | ClockSeconds-vc616-1.6.36-api102.apk |
| Deliverable (legacy debug) | ClockSeconds-vc616-1.6.36-test-legacy.apk |
| Deliverable (legacy release) | ClockSeconds-vc616-1.6.36-legacy.apk |

## Highlights in This Round (user-facing version)

- **Status bar time prefix/suffix**: two independent sets of custom text can be configured as "before the time", "after the time" or "both"; a new font-size slider (40–140%, 100% = the time's font size); the year-month-day mode now renders on two lines (year on top, month/day below).
- **Prefix/suffix tinting and adaptivity**: with tinting off, the prefix/suffix fully follow the system text color and change together when switching between light and dark scenes; with tinting on, they can use the same gradient band as the time; neither the "fixed red color" nor the "one beat behind the time" problem occurs any more.
- **Stability fixes**: after seconds display is turned off, the prefix/suffix are no longer overwritten by the system; the clock is still recognized when the year-month-day is placed in front of it; the prefix/suffix are restored immediately after unlock; dragging the slider no longer tilts the card.
- **Runtime diagnostics**: new font-size effect check, prefix/suffix color check, raw device/slot parameters and on-site records of the unlock restore; diagnostic results can be exported for the user to send back.
- **Home-screen widgets**: the five widgets adapt proportionally to slots across device models; second-level time is now driven by the launcher's own TextClock; fixed font scaling, weather fetch retry, and card background and rounded-corner issues on some device models.
- **Hide module app icon**: a settings toggle hides the module launcher icon to reduce clutter and restores it when needed.
- **Tinting and battery**: the whole icon row is gradient-tinted, and the low-battery digits and level bar stay readable; while not charging, the white fill bar is no longer mistaken for digits and keeps following the gradient; while charging, the white level digits are extracted and preserved so the current percentage stays visible inside the battery; wave-cut gradients now use solid colors for the top and bottom halves, avoiding a fade to white on the right.
- **Power-drain test**: new screen-off standby A/B mode, in which a precise alarm automatically switches/ends each segment at its end and records screen-off evidence.

## Version Overview

| Version | Theme |
| --- | --- |
| vc616 | [vc616] 1.6.36 |
| vc615 | [vc615] 1.6.35 |
| vc614 | [vc614] 1.6.34 |
| vc613 | [vc613] 1.6.33 |
| vc612 | [vc612] 1.6.32 |
| vc610 | [vc610] 1.6.30-theme-color-sync |
| vc609 | [vc609] 1.6.29-unlock-force-mark |
| vc608 | [vc608] 1.6.28-unlock-diag |
| vc606 | [vc606] 1.6.26-unlock-mark-reapply |
| vc605 | [vc605] 1.6.25-leading-date-parse |
| vc604 | [vc604] 1.6.24-mark-adaptive-color |
| vc603 | [vc603] 1.6.23-date-gradient |
| vc602 | [vc602] 1.6.22-date-align-color |
| vc601 | [vc601] 1.6.21-mark-persist-stacked-date |
| vc600 | [vc600] 1.6.20-mark-text-both-sides |
| vc599 | [vc599] 1.6.19-mark-text-per-position |
| vc598 | [vc598] 1.6.18-size-effect-check |
| vc597 | [vc597] 1.6.17-slider-live-tilt-off |
| vc596 | [vc596] 1.6.16-mark-size-slider |
| vc595 | [vc595] 1.6.15-battery-level-kept |
| vc594 | [vc594] 1.6.14-battery-digit-visible |
| vc593 | [vc593] 1.6.13-prefix-suffix-modes |
| vc592 | [vc592] 1.6.12-wave-flat-halves |
| vc591 | [vc591] 1.6.11-wave-no-fade |
| vc590 | [vc590] 1.6.10-gradient-battery |
| vc589 | [vc589] 1.6.9-icon-vivid-location |
| vc588 | [vc588] 1.6.8-review-size |
| vc587 | [vc587] 1.6.7-review-fix |
| vc586 | [vc586] 1.6.6-preview-time-lime-size |
| vc585 | [vc585] 1.6.5-dial-rotation |
| vc584 | [vc584] 1.6.4-clock-regression |
| vc583 | [vc583] 1.6.3-clock-font-scale |
| vc582 | [vc582] 1.6.2-launcher-clock |
| vc581 | [vc581] 1.6.1-diagnostic-raw |
| vc580 | [vc580] 1.6.0-slot-height-correct |
| vc579 | [vc579] 1.5.9-card-bg-inset-fix |
| vc578 | [vc578] 1.5.8-wide-slot-reflow |
| vc577 | [vc577] 1.5.7-device-layout-report |
| vc576 | [vc576] 1.5.6-battery-toggle-tint |
| vc575 | [vc575] 1.5.5-place-one-city |
| vc574 | [vc574] 1.5.4-boost-cap-1.2 |
| vc573 | [vc573] 1.5.3-natural-digit-shape |
| vc572 | [vc572] 1.5.2-corner-clip-picker-names |
| vc571 | [vc571] 1.5.1-adaptive-all-widgets |
| vc570 | [vc570] 1.5.0-adaptive-relayout |
| vc569 | [vc569] 1.4.5-widget-labels-hidden |
| vc568 | [vc568] 1.4.4-lime-dots-to-edge |
| vc567 | [vc567] 1.4.3-lime-hourly-scale |
| vc566 | [vc566] 1.4.2-autumn-dial-left-half-again |
| vc565 | [vc565] 1.4.1-autumn-dial-left-half |
| vc564 | [vc564] 1.4.0-autumn-dial-half |
| vc563 | [vc563] 1.3.99-autumn-clock-gap |
| vc562 | 1.3.98-autumn-corner-fix (vc562) |
| vc561 | 1.3.97-autumn-edge-fix (vc561) |
| vc560 | 1.3.96-font-adaptive (vc560) |
| vc559 | vc559 (2026-12-03) — unified proportional adaptive scaling for the five home-screen widgets |
| vc558 | vc558 (2026-12-03) — time suffix restored to the classic style |
| vc557 | vc557 (2026-12-03) — time suffix fills the fixed clock slot |
| vc555 | vc555 (2026-12-02) — build and release audit fixes |
| vc554 | vc554 (2026-12-02) — preview toolbar final polish |
| vc553 | vc553 (2026-12-02) — adaptive tinting for toolbar icons |
| vc552 | vc552 (2026-12-02) — preview page toolbar sections |
| vc551 | vc551 (2026-12-02) — preview buttons and weather retry |
| vc550 | vc550 (2026-12-02) — settings page and preview page cleanup |
| vc549 | vc549 (2026-12-02) — Coast Ticket added to the widget preview with names labeled |
| vc548 | vc548 (2026-12-02) — fixed data validity of the screen-off standby power test |
| vc547 | vc547 (2026-12-02) — screen-off standby mode added to the power-drain test |
| vc355 | v1.3.2 (stable release vc355 / 2026-11-19) — fixed false update prompt for the modern package |

## Per-Version Update Records

## [vc616] 1.6.36

### Fixes
- Activation PING now retries twice (4s + 2.5s + 2.5s) before showing the warning; a PONG, page leave, or manual recheck cancels the remaining retries.
- PONG carries the package name, so a still-running other flavor is no longer mislabeled as an old version.

### Verification
- PHK110 legacy vc616: after a root SystemUI restart, the settings page receives v1.6.36-test.clockprobe and reports ACTIVE_YES.

## [vc615] 1.6.35

### Fixes
- Cold-start ExceptionInInitializerError: the static Handler was created before the main Looper existed, so LSPosed failed to load ClockSecondsModule and the module never injected. The Handler is now lazy-initialized.

### Verification
- LSPosed logs confirmed Handler.<init> with a null Looper in the old build; vc615 after a root SystemUI restart (PID 4636 to 25791) loads cleanly and reports ACTIVE_YES.

## [vc614] 1.6.34

### New
- Layered activation self-check: after a 4s PING timeout, the heartbeat is compared against the current boot to distinguish never-injected, injected-but-no-response, and version mismatch.
- Temporary-root hint; the diagnostic report includes an activation block, and a local activation-only document can be downloaded even when the module does not respond; the other flavor is identified separately.

### Verification
- Six ActivationVerdictTest cases pass; a synthetic legacy PONG exercises the other-flavor branch; the device reports ACTIVE_YES.

## [vc613] 1.6.33

### Release

- Formal release of the changes after vc612: the hide-module-icon toggle and the battery percentage visibility fixes (unplugged 100% fill/digits and charging 100% digits). The code fixes are the same as vc612 plus the icon toggle; the version is bumped so the updater and the Xposed-Modules-Repo can detect a new release.

### Verification

- PHK110 with `AC powered=true / status=2 / level=100`: after a SystemUI restart, the battery body shows white `100` and the charging bolt remains visible.
- Four packages vc613 / 1.6.33 share the release signature `2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e`; i18n passes.

# Changelog

## [vc612] 1.6.32

### Fixes

- **The battery fill bar turns white / shows a white bar and the digits turn black when not charging**: vc594 separated "opaque + neutral white" pixels out of the battery gradient mask and drew the level digits separately in the system white. While not charging, the system's own fill bar is also white (real screenshots show a horizontal white bar), so the same rule misclassified it as digits; the fill bar therefore bypassed the whole-row gradient and rendered white, while the dark digits were not among the candidates and instead stayed on the gradient layer as black text. While charging the fill is green with high chroma, which never triggers the rule, so the problem was visible only in the not-charging state.
- Stepwise verification: adding only the connected-component size filter still left a single white block; after also adding the "full-row white coverage ≥ 25%" fill-band detection, the fill returned to the gradient mask and only small strokes remained in the digit layer.
- **Battery digits disappear while charging**: while charging the system changes the battery fill to green/red but keeps the level digits white; the old path tinted the white digits together with the body, so they became the same color and vanished. Charging now extracts "opaque + neutral white" glyph pixels before tinting and draws them in a separate white layer; the not-charging fill/digit separation is unchanged, so no white bar is reintroduced.

### Verification

- New/extended StatusIconBatteryGlyphTest: a wide white fill (including cases split into several segments by dark digits) enters the gradient mask, while small white digits continue to be drawn separately; the unit test passes.
- All four packages pass the gate with versionCode=612 / 1.6.32 and the release signature, i18n passes; archived in dist/vc612.
- PHK110 physical device: the stock 610 build reproduces the white bar/black digits; the 610 baseline plus the connected-component filter alone is still white; after the full-row coverage fix on the 610 baseline and a SystemUI restart, the fill is a red gradient, the empty slot is light pink, and the white digits remain. Both the debug and the release package were re-checked.
- Published to the GitHub main repository: `main`, annotated tag `v1.6.32`, and updated Release assets. The Xposed-Modules-Repo module repository was not changed in this run.

> **Restart SystemUI or the device after an over-install / module update.** Replacing the APK does not unload code already injected into `com.android.systemui`; without a restart the status bar keeps running the old logic. Settings-only changes take effect immediately without a restart.

## [vc610] 1.6.30-theme-color-sync

### Fixes
- **The prefix/suffix color lags one beat behind the system time when switching between light and dark scenes**: the prefix/suffix color span read view.getCurrentTextColor() when it was written, and on a theme switch the system only changes the text color without rewriting the text, so the span keeps the old color and only updates on the next setText/touch. The status bar onDraw now records the system text color per view and, on detecting a change, immediately rebuilds the prefix/suffix span (rewriting once even when the characters are identical), so the color changes in the same frame as the time.

### Verification
- All four packages pass the gate with versionCode=610 / 1.6.30-theme-color-sync and the release signature, i18n passes; archived in dist/vc610.
- Light/dark switching comparison on a physical device is pending confirmation from the other user.

## [vc609] 1.6.29-unlock-force-mark

### Fixes
- **Post-unlock restore blocked by a role guard**: vc608 diagnostics showed unlockBefore/unlockAfter both at 18:44 (time only), meaning the restore ran but wrote nothing — at the moment of unlock the view had not yet been classified as writable, so applyRedToBaseText returned early. After unlock/screen-on the module now retries at 350ms / 1200ms / 2500ms, and if the text is unchanged after the normal restore it runs one more forced rebuild restricted to "status bar clock + text that looks like a clock" (idempotent, no write when identical).
- unlockWrote is now true only when "the text actually changed"; "attempted" is no longer counted as "written successfully".

### Verification
- All four packages pass the gate with versionCode=609 / 1.6.29-unlock-force-mark and the release signature, i18n passes; archived in dist/vc609.
- Pending: after the other user installs the build, performs one lock-unlock cycle and exports diagnostics, to confirm unlockAfter carries the date.

## [vc608] 1.6.28-unlock-diag

### New
- **On-site record of the unlock restore**: in the ACTION_USER_PRESENT / ACTION_SCREEN_ON broadcasts the module now actively restores the prefix/suffix once (vc607) and records for that attempt "text before restore / text after restore / recognized as status bar clock / enabled / actually written / cumulative count" in the diagnostics. When the user's phone is not with the developer, one lock-unlock cycle plus a diagnostics export is enough to tell "never written back" from "written and then washed out by the system".
- The settings page [Time prefix/suffix font size] gains a "Last unlock restore" row that shows the above conclusion directly.

### Verification
- All four packages pass the gate with versionCode=608 / 1.6.28-unlock-diag and the release signature, i18n passes; archived in dist/vc608.
- Lock screen/unlock verification on a physical device is pending another user exporting vc608 diagnostics.

## [vc606] 1.6.26-unlock-mark-reapply

### Fixes
- **The prefix/suffix do not appear after unlocking the lock screen and only show up after touching the screen**: with seconds display off, the status bar clock's onDraw restored only colors, not the prefix/suffix; after unlock SystemUI rebuilds the clock text but no longer calls setText, so the prefix/suffix stay absent until a touch triggers refreshClock. The status bar onDraw now runs an idempotent applyRedToBaseText when seconds display is off and the prefix/suffix are enabled (zero setText when the text matches), restoring the prefix/suffix on the first frame after unlock.

### Verification
- All four packages pass the gate with versionCode=606 / 1.6.26-unlock-mark-reapply and the release signature, i18n passes.
- Lock screen/unlock re-checking on a physical device requires manual action by the user (lock screen testing only observes, it does not unlock automatically).

## [vc605] 1.6.25-leading-date-parse

### Fixes
- **The prefix/suffix disappear entirely when the year-month-day is placed before the time**: M098FE's vc604 diagnostics showed that once the clock text became "2026/12/5 18:01", the parser returned timeLike=false, roleReasons=no-time-text, writable=false — because ClockTextParser requires the text to start with HH:mm, so a leading date made the whole string count as a non-clock, the module stopped writing back, and the prefix/suffix vanished as soon as the system rewrote the text. The parser now strips a leading date first (2026/12/5, 12/5, 2026年12月5日 — the localized year-month-day form — and similar) before matching the time, while Parsed.original still keeps the complete original text for rebuilding the prefix/suffix.

### Verification
- Two new ClockTextParserTest cases: leading date + time, and leading date + time + weekday suffix; unit tests pass on all four variants.
- All four packages pass the gate with versionCode=605 / 1.6.25-leading-date-parse and the release signature; archived in dist/vc605.
- Physical-device re-verification is pending reconnection of the device (the adb device disconnected while closing out this round).

## [vc604] 1.6.24-mark-adaptive-color

### Fixes
- **When neither the time nor the prefix/suffix is tinted, the default prefix/suffix color differs from the time and does not adapt to the background**: the old logic applied a 70% black fade to the prefix/suffix when the font size was below 100%, which was not the same color set as the time. Turning "prefix/suffix color" off now makes them fully follow the system text color, letting the system choose black or white for the background; turning it on still uses the user's color.

### Diagnostic enhancements
- markCheck in runtime diagnostics gains colorOn / hourColorOn / gradientOn / adaptiveColor / viewTextColor / markColor / followsSystem fields.
- The settings page [Time prefix/suffix font size] gains two rows, "prefix/suffix color (follow system/custom, background adaptation switch)" and "system text color / actual prefix/suffix color", so it is obvious at a glance whether they match.

### Verification
- PHK110 physical device: with mark_color=0, the time gradient off and a white background, the time and both date lines are black; the diagnostics read back viewTextColor and markColor as exactly equal with followsSystem=true.
- All four packages pass the gate with versionCode=604 / 1.6.24-mark-adaptive-color and the release signature.

## [vc603] 1.6.23-date-gradient

### Fixes
- **"Year-month-day" tinting degrades to a fixed red and does not follow the time's gradient**: GradientTextSpan is a CharacterStyle and does not pass the shader to ReplacementSpan's draw(), so the custom two-line drawing cannot obtain the gradient. The date span now builds its own horizontal gradient from the same start and end colors as the time; in real screenshots the date runs from green to purple in the same color set as the time; solid-color and faded scenes still use a solid color.
- **Clicking/focusing the "before the time / after the time" inputs for custom text in the settings page tilts the entire card**: EditText was added to PressTiltEffect's built-in feedback control exclusion list, matching Switch / SeekBar; press tilt on the rest of the card is unchanged.

### Verification
- PHK110 physical device: with mark_color=1 and the time gradient on, the two year-month-day lines show a green→purple gradient, the time gradient is unaffected, and both lines stay center-aligned with the time.
- All four packages pass the gate with versionCode=603 / 1.6.23-date-gradient and the release signature, i18n consistency passes.

## [vc602] 1.6.22-date-align-color

### Fixes
- **The two year-month-day lines sit too low**: the center of the two date lines is now aligned with the center of the time digits (computed from the time baseline offset) instead of falling below the time.
- **The year-month-day is not tinted with the prefix/suffix color**: the shader attached to the gradient paint covers setColor in custom drawing; the two-line date drawing now clears the shader first and then uses the solid color that corresponds to the prefix/suffix color (the endpoint color for gradients, the first color for solid), so in real screenshots the date is tinted together with the time digits once enabled.
- **Two identical font-size captions appear above the font-size slider in the settings page**: the duplicate addMarkCaption was removed, keeping only the one inside the slider row.

### Verification
- PHK110 physical device: the two year-month-day lines are center-aligned with the time; with mark_color=1 the date shows red (the time's first color) and the time gradient is unaffected.
- All four packages pass the gate with versionCode=602 / 1.6.22-date-align-color and the release signature, i18n consistency passes.

## [vc601] 1.6.21-mark-persist-stacked-date

### Fixes
- **With status bar seconds display off, the time prefix/suffix disappear after a while or when switching screens**: in another user's (M098FE / Xiaomi) diagnostics markCheck.state=ok and loadedPercent=70, but pick.text held only 16:56 — the module had written the prefix/suffix and the system then rewrote plain text, losing it. Root cause: with seconds off, the only restore path, applyRedToBaseText(), returned early when there was "no color span to maintain" (all digit positions following the system), skipping the prefix/suffix with it. That path now maintains the prefix/suffix as well: it short-circuits without writing when the text matches, writes back immediately when the text has been washed out, and when only the prefix/suffix need maintenance it neither falsely reports lost tinting nor triggers the fallback ticker.

### New
- **"Year-month-day" mode now renders on two lines**: following the effect supplied by the user, the year is on top (e.g. 2026) and the month/day below (e.g. 12/5), with the position still decided by "before the time / after the time / both". A ReplacementSpan draws the two lines inside the original single-line height, so the status bar clock layout is unchanged and TextView singleLine cannot affect it; the actual width of the two date lines takes part in slot scaling at roughly 55% of the single-line estimate.

### Verification
- PHK110 physical device (status bar seconds display off throughout): three screenshots — at t0, at t+45s, and after switching through the notification shade — all keep the two date lines while the time advances normally by the minute; the switch reads back enabled=0 three times.
- All four packages pass the gate with versionCode=601 / 1.6.21-mark-persist-stacked-date and release signature 2850e82a…, i18n 245 keys pass.

## [vc600] 1.6.20-mark-text-both-sides

### New
- **New position "both"**: custom text can be shown on both sides of the time at once, rendering as "front text time back text". In custom mode the front takes the "before the time" set and the back the "after the time" set; built-in content such as day of week / time period / date appears only once, in front, and is not repeated on both sides.
- **Both text segments share one scaling**: slot headroom is computed from the combined width of the two segments, so the front is never compressed while the back is not (which would look like two different font sizes).

### Verification
- PHK110 physical device: with position=2 at 100% it shows "AB 16:21:10 YZ", and at 60% both segments shrink together; the settings page has three position tabs (before / after / both) and the summary shows "Custom · Both · xx%".
- settings_mark_position_both was added for 22 languages; i18n consistency passes and all unit tests pass on the 4 variants.

## [vc599] 1.6.19-mark-text-per-position

### Fixes
- **"The font size cannot be changed" on models such as NX741J**: in the user-exported diagnostics `markCheck` showed `settingsPercent=140 / loadedPercent=140` (the setting did reach the module), but `clockPx=39 / expectedPx=55 / appliedPx=19 / fit=true` — compressed back to 0.49× by slot adaptation. Root cause: on such models the clock View is `wrap_content` (NX741J's AOSP `statusbar.policy.Clock` is 143px wide while the time itself already occupies 140px), yet the module treated "the view's current width" as slot headroom, so any font size was compressed back to the original. A `wrap_content` clock is now left to the layout to size itself and is no longer compressed by view width; runtime diagnostics' `markCheck` also gains a `wrapClock` field so the next export shows at a glance whether this kind of clock is involved.

### New
- **Custom text supports separate "before the time / after the time" sets**: in `Custom` mode two inputs appear (reusing the "before the time / after the time" wording, with no new language keys), each saved independently (new key `coloros_clock_seconds_mark_custom_before`, the old key continues to serve as "after"), and the status bar takes the set that matches the current position; users who had only one set before the upgrade and had selected "before" automatically keep their old text instead of suddenly seeing it empty.

### Verification
- PHK110 physical device: `position=before` shows "Good morning 15:49:31" and `position=after` shows "15:49:46 Good night", the two sets do not interfere; the settings page shows both inputs and the summary "Custom · After time · 71%".
- The NX741J side of the fix needs the user to install the build and re-check (this round only regressed locally: fixed-width clock behavior is unchanged).

## [vc598] 1.6.18-size-effect-check

### Fixes
- **Dragging the font-size slider, the card's state write-back pulls the thumb back and the control feels stuck**: `syncMarkCard()` called `setProgress(mCfgMarkPercent)` after every apply, and `mCfgMarkPercent` is the "last committed" value, one step behind the finger — the finger moves forward and the code pulls the thumb back, so the back-and-forth tug looks like a lock-up and the final value may not be where the finger stopped. While dragging (`mMarkSizeTracking`) only the summary row is refreshed now and the slider progress is no longer written back; a single sync happens after release.

### New
- **Runtime diagnostics gains a [time prefix/suffix font size] check** (requested by the user on 2026-12-05: "check whether the font size takes effect"):
  - Every time the module actually writes the span it records "time font size px / actually applied px / whether compressed by the slot / timestamp", sent back with the diagnostics JSON's `markCheck`;
  - The settings page lists "slider setting / value used by the module / status bar time font size / expected px / actual px / slot compression" line by line and gives a conclusion:
    - `off`: the master prefix/suffix switch is off, so the font size would not be displayed anyway;
    - `no_mark`: the additional text has not been drawn yet (empty content or the clock not redrawn);
    - `stale`: the module is still using the old percentage → the broadcast/disk write did not arrive;
    - `mismatch`: the percentages match but the actual px does not → the clock was not redrawn at the new size;
    - `ok_fit`: effective, but compressed by the status bar slot;
    - `ok`: effective.

### Verification
- PHK110 physical device (vc598): the user-exported diagnostics show `markCheck` as `state=ok, settingsPercent=69, loadedPercent=69, clockPx=46, expectedPx=32, appliedPx=32, fit=false`, matching the on-screen text: "slider 69% / module 69% / status bar time font size 46px (expected 32px) / actually applied 32px / conclusion: effective ✓".
- Drag re-test: a slow 2.5s drag stored 65 → 76 → 89 → 100 → 112 → 124 → 130, persisting 130 on release; tapping the track 66 → 121 → 65 also takes effect.
- All four packages vc598/1.6.18-size-effect-check pass the gate.

## [vc597] 1.6.17-slider-live-tilt-off

### Adjustments
- **The font-size slider now takes effect live while dragging** (requested by the user on 2026-12-05): previously a 120ms debounce meant every change during a continuous drag was cancelled by the next one, so in practice it "only changed on release". This is now throttled: the first change is committed immediately, then at most one commit every 60ms, with a final change inside the throttle window sent once more so the final value is persisted. On a physical device a single 2.5s drag changed the stored value continuously through 60 → 75 → 89 → 104 → 121 → 133 while the status bar font size followed.
- **The slider no longer triggers the card's press 3D tilt** (consistent with switches): `PressTiltEffect` previously skipped whole-card tilt/scale only for `Switch`; `SeekBar` is now included in "controls with their own feedback". Device comparison: holding the slider for 1s changed only about 9 thousand pixels on screen (the status bar seconds and the thumb glow), while holding elsewhere on the card changed 1.39 million pixels (whole-card tilt), showing tilt is disabled only for the slider and unchanged elsewhere.

### Verification
- PHK110 physical device: `input swipe` slow-dragged over 2.5s across the whole track, and reading back the Secure value every 250ms showed continuous change; the final value of 122% was persisted on release.
- Press-tilt comparison screenshots (base / pressing the slider / pressing the card): about 9 thousand pixels changed while the slider was held, 1.39 million while the rest of the card was held.
- All four packages vc597/1.6.17-slider-live-tilt-off pass the gate.

## [vc596] 1.6.16-mark-size-slider

### Adjustments
- **The suffix text size changed from two levels ("normal / smaller") to a slider** (requested by the user on 2026-12-05): range 40%–140%, default at **100% = the status bar time's font size**; the value is shown live while dragging (e.g. "100%") and applies about 120ms after the finger stops, so there is no need to release and wait for a commit.
- Size storage changed from "0 = normal / 1 = smaller" to a percentage. Old values migrate on upgrade: 0 → 100%, 1 → 62% (existing users see no change); the default becomes 100%.
- The prefix/suffix size still **automatically follows the status bar time's actual font size**: the module reads the clock View's `getTextSize()` every time (measured 46.0px ≈ 13.1sp on PHK110 at density 560) and multiplies it by the slider percentage; changing the system font size updates the prefix/suffix accordingly.
- Below 100% the 70% opacity fade is kept (the look of the old "smaller" level); at ≥100% the time's own color is used.
- When the slot is short, only the additional text shrinks and the time size stays put (vc593's fix for clipping the last seconds digit is kept), and a first-frame issue was fixed: while the view is not laid out yet (width 0) the module no longer guesses the slot from `minWidth`, so the prefix/suffix are not momentarily squeezed to 30%.

### Verification
- PHK110 physical device: two slider taps wrote 64% / 50%, tapping the left end gave 40%, and the persisted value followed the taps; after setting the stored value to 45% / 100% / 130% and restarting SystemUI, the status bar weekday suffix became smaller (faded gray) / the same size as the time / clearly larger than the time respectively, while the time's own font size never changed.
- Settings page as photographed: the "Font size" row shows "100%" on the right with the slider below it, the thumb at 60% (the position of 100 within the 40–140 range), and the summary shows "Day of week · After time · 100%".
- Unit tests added `markSizePercent_legacyValuesMigrate` (0→100, 1→62) and `markSizePercent_clampedToSliderRange` (negative and out-of-range clamping), and the original default assertion was updated to 100%.

## [vc595] 1.6.15-battery-level-kept

### Fixes
- **After tinting, the battery looks permanently full** (user feedback 2026-12-05: at only 7% charge the tinted battery was filled solid, while with tinting off only a small green segment showed). The cause was that vc590, to keep the battery from looking lighter than neighboring icons, raised the alpha of every non-transparent battery pixel to full, flattening the empty slot and the level fill into one layer, so once the same gradient was laid over them the charge level could not be seen.
- Real-device measurement of the true composition of `battery_icon_view` (91×56, 5096 pixels): the empty slot is **white alpha 69** (2384 px), the outer stroke is white alpha ≈ 122 (129 px), the level fill is **green alpha ≈ 220** (400 px, e.g. `#DC69CB73`), and the level digits are white alpha 255. The empty slot and the fill are both at full luminance, **distinguishable only by alpha** — the previously tried "classify by luminance" and "classify by chroma" approaches both judged the whole battery opaque and were ruled out by measurement.
- `StatusIconBatteryGlyph.bodyAlpha()` now has two tiers: alpha ≥ 110 (outer stroke, level fill) is kept at the full 255; alpha < 110 (empty slot) keeps the system's own 69/255 (about 27%), preserving anti-aliased edges proportionally. The tinted level bar is thus as long as it is untinted, while the border and fill stay saturated and opaque instead of regressing to "the whole battery looks washed out".
- The level digits are still drawn by vc594's separate glyph layer (white and readable at any charge level).

### Verification
- PHK110 physical device with tinting on: at 60% about 60% of the battery's left side is bright pink fill and the right side is a dark purple empty slot; at 5% (real charge) the whole battery is a dark purple empty slot with only a small fill segment, matching the charge display with tinting off.
- Column-by-column luminance profile: empty-slot columns 67–71, fill-segment columns 88–150, a difference of ≥ 2×; essentially the same as the empty-slot luminance of the untinted reference frame (66–82).
- The 9 `StatusIconBatteryGlyphTest` cases were updated to real-device alpha samples (0/34/69/122/220/255), asserting monotonicity and "fill ≥ 2× empty slot".

## [vc594] 1.6.14-battery-digit-visible

### Fixes
- **At low battery the tinted battery's level digits disappear** (user feedback 2026-12-05: at about 20% the digits were invisible with tinting on and visible with it off). Real-device measurement: ColorOS draws the percentage digits directly into the `battery_icon_view` bitmap — the body is `#45FFFFFF` (white alpha 69), the outer stroke alpha ≈ 153, and the digits are `#FFFFFFFF` (white alpha 255) — **the body and the digits are both white and distinguished only by alpha**; the level fill is green `#24B232`.
- Root cause: the tinting pipeline flattened alpha — the whole-row gradient tints through an alpha mask, vc590 raised the battery's non-transparent pixels to full alpha, and vc478 pressed bright glyph pixels down to alpha 64; combined, the whole battery (digits included) landed at roughly 25% alpha. At high charge the body is bright and dark digits stay legible; at low charge the body is a dark base and the digits blend into the background, so they vanish completely. That same alpha compression was also the root cause of "the whole battery looks washed out while charging".
- New `StatusIconBatteryGlyph`: glyph pixels that are "opaque (alpha ≥ 200) + neutral white (chroma difference ≤ 24) + not on the edge stroke (inset 3px)" are lifted out of the gradient mask into a separate layer and drawn above the gradient body in the system's original color (white); the body is still tinted as a whole per vc590. If glyph pixels exceed 45% of the opaque pixels (the entire icon is opaque and cannot be distinguished), layering is abandoned automatically and the original whole-block tinting is used.
- Removed vc478's "press bright glyph pixels down to alpha 64" and the `isChargingBatteryBodyView`/`isChargingBatteryBody` code that stopped being used with it; the level digits' `battery_percentage_view` no longer takes part in icon tinting and keeps the system text color.

### Verification
- PHK110 three-state screenshots (tinting on): charging at 60% → white "60", not charging at 20% → white "20", real 7% → white "7"; the lightning bolt and WiFi/5G are still tinted by the whole-row gradient.
- Tinting on/off comparison: 155 / 155 pure white pixels in the status bar (the digit pixels are exactly identical, showing the digits are neither made transparent nor colored).
- 9 new unit tests in `StatusIconBatteryGlyphTest`, with samples taken directly from measured device colors and alphas.
- Known trade-off (resolved in vc595): this build still followed vc590's full-alpha approach, so with tinting on the fill segment and the empty slot formed one solid gradient block and the charge level could not be seen; vc595 tiers by the original alpha and restores the level bar.

## [vc593] 1.6.13-prefix-suffix-modes

### New
- The status bar time "prefix/suffix" supports four kinds of content: time period / day of week / year-month-day / custom, mutually exclusive single choice; the position supports "before the time / after the time", and the font size supports "normal / smaller".
- New "show color" switch, off by default. When on: if the time uses a gradient, the prefix/suffix share the same whole-row gradient band as the time; if the time is a solid color, the prefix/suffix automatically take the color the time is tinted with. When off, the system text color is kept, and the smaller level still fades at 70%.
- The year-month-day is now slash-separated digits without zero padding (e.g. 2026/12/5), replacing the previous full long date generated in the current language.

### Fixes and improvements
- The prefix/suffix font size is now converted from the time's actual font size: normal = the same size as the time, smaller = 0.62× the time; long prefixes such as the year-month-day only shrink the additional text by slot headroom, keeping the time size and not clipping the last seconds digit (computed from the measured shaped width of the whole string and the visible clip area).
- Custom text input now takes effect immediately with a 150 ms debounce instead of waiting for the input field to lose focus; after the IME is dismissed (back key or tapping empty space) focus is actively cleared and the cursor hidden, so the cursor no longer keeps blinking after leaving the IME.
- Tab wording "Custom text" shortened to "Custom".
- Physical-device verification: on PHK110 the year-month-day prefix shows 2026/12/5 02:51:32 in full, with the date and time on the same whole-row gradient; with the gradient off, the suffix takes the time's first color; the settings page shows the "Custom / After time / Normal / Show color" switches.
- Four-package gate: vc593 / 1.6.13-prefix-suffix-modes passes 166 unit tests per variant, i18n is consistent across 243 keys, all four packages have versionCode=593 with the same release signature 2850e82a…; the four versioned APKs in dist/vc593 are byte-identical to the build outputs.

## [vc592] 1.6.12-wave-flat-halves

### Adjustments
- The wave cut no longer uses a horizontal gradient: the user explicitly asked that the wave cut have no horizontal gradient either. `GradientShaderFactory.waveBitmap()` changed from "top half c0→midpoint, bottom half c1→midpoint" to "top half solid c0, bottom half solid c1", keeping only the sinusoidal wave boundary; no horizontal gradient, towardWhite or blended midpoint remains.
- The change lands in one shared factory: the settings page preview, the status bar time/icons, the notification shade, the desktop digital clock and every other caller that uses the wave cut take effect together; the other 10 gradient styles are untouched.
- Verification: a local render with the screenshot endpoints #F8325C → #0000FE still varies at the right end in vc591, whereas in vc592 the top half is solid red and the bottom half solid blue; PHK110 vc592 screenshots of the main preview and the status bar confirm that each digit is one color on top and one below, with no horizontal gradient, while the wave boundary remains. All four packages vc592/1.6.12-wave-flat-halves pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc592 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc591] 1.6.11-wave-no-fade

### Fixes
- **The wave-cut gradient fades to lighter from left to right**: the shared `GradientShaderFactory.waveBitmap()` previously graded each half from the endpoint color to a bright companion color `towardWhite(..., 0.55)`, so the right end was inevitably washed white. Both halves now transition to the blended midpoint of the two endpoint colors, keeping the horizontal gradient and the sinusoidal wave boundary but no longer fading toward white.
- The change lands in one shared factory: the settings page preview, the status bar time/icons, the notification shade, the desktop digital clock and every other caller that uses the wave cut take effect together; the other 10 gradient styles are untouched.
- Verification: a local render with the screenshot endpoints #F8325C → #0000FE gives a pinkish-white/light blue right end in the old version and a saturated purple right end in the new one; PHK110 vc591 screenshots of the large preview on the main settings page and of the status bar confirm the right end no longer whitens and the wave boundary remains. All four packages vc591/1.6.11-wave-no-fade pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc591 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc590] 1.6.10-gradient-battery

### Fixes
- **Status bar icons return to a whole-row gradient**: vc589 wrongly judged "the battery occasionally looks lighter" to be a problem with the gradient's intermediate colors and switched every icon to a solid color, when the overall gradient was in fact the design. vc590 reverts vc589's per-icon solid-color drawing and its lightening of icon color stops, restoring vc588's whole-row gradient shader + DST_IN mask, so the icon row colors are back to what they were.
- The real root cause of the battery occasionally looking lighter: ColorOS's battery body/charging bolt bitmap carries a semi-transparent fill of its own, and since the whole-row gradient uses DST_IN and masks by alpha only, the whole battery blended with a light wallpaper into pinkish white, while adjacent opaque WiFi/5G icons looked normal. vc590 raises alpha to full only for the non-transparent pixels of battery-type icons; the level digits remain a cut-out at alpha=0 and the shape, position and whole-row gradient are unchanged; the existing white-digit-notch logic in the charging state is kept.
- Verification: three consecutive PHK110 frames of vc590 are pixel-identical across the icon area except for the network-speed digits, and the battery's main color is identical in all three frames; the battery outline/bolt is as saturated and opaque as the adjacent 5G/WiFi, and the digits 77 are crisp. All four packages vc590/1.6.10-gradient-battery pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc590 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc589] 1.6.9-icon-vivid-location

### Fixes
- (This icon conclusion was corrected in vc590: the overall gradient must not be changed and vc590 restored it; the real cause of the lightening is the battery bitmap's semi-transparency.) Status bar icons sometimes looked lighter when tinted: the icon row reused the clock's 11-stop gradient (red→blue/green), whose intermediate colors have low saturation, so thin-line icons (WiFi, 4G, signal) landing on an intermediate color looked pinkish or pale; the semi-transparent white stops in the color stops also lightened the icons overall. The icon row's color stops are now uniformly de-lightened (saturation ≥ 0.70, luminance ≤ 0.95, forced opaque, near-white stops switched to the primary hue), and each icon is drawn in a single color (the color is still taken from the whole-row gradient by position, but there is no longer a red-blue gradient inside an icon). Two sampled device frames gave exactly identical colors.
- The widget location address showed only one city when there were two: vc575 had merged the two cities into one to fix "Jinhua · Yiwu". As requested by the user, both cities are shown again: `PlaceNames.fromApi/fromCache` keep both the prefecture-level city and the county-level city, so two different cities output "Jinhua · Yiwu" and identical ones are shown once; the ordinary "Shenzhen · Longhua" stays as it was. PlaceNamesTest covers 7 cases.
- Verification: after temporarily injecting a "Jinhua / Yiwu" cache, the Lime widget preview showed "Jinhua · Yiwu"; normal after restoring the real cache. All four packages vc589/1.6.9-icon-vivid-location pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc589 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc588] 1.6.8-review-size

### Font-size wrap-up after the independent re-review
- The second round of independent re-review (device screenshots only) gave quantified results: vc587's Lime large-time ink height was 26.2% of card height versus 26.8% in the original; the time/location row height ratio was 3.41 versus 3.71 in the original; every other item (no occlusion, dial gap, HH:mm:ss integrity, weather / Coast Ticket) passed.
- Fix: the Lime large-time design font size went from 420 to 456 and the width constraint from 1740 to 1800 (design coordinates), with the time row's top padding kept at design coordinate 150. In screenshots the digit ink matches the original's level and still does not occlude the location row, the weather text on the right or the forecast circles at the bottom.
- Verification: all four packages vc588/1.6.8-review-size pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc588 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc587] 1.6.7-review-fix

### Independent visual review and fixes
- A fresh independent visual review was carried out as requested by the user: a read-only subagent judged each of the five widgets from device screenshots alone, without reading source code, and gave PASS/FAIL; the original reference image (477×194) was also normalized and compared with the vc586 Lime card.
- Review conclusions: the desktop digital clock, weather clock and Coast Ticket passed; the Lime weather clock FAILED — the large time had reached about 96% of the original, but the clock as a whole sat about 15% of card height too low, leaving about 22% of card height of emptiness between the location row and the clock, and the digit bottoms touched the first forecast circle. For the Autumn Tree clock, the dial running past the edge, the whitespace and the hour hugging the left edge are a composition the user had repeatedly asked to keep, so they were not changed this round.
- Fix: LimeWeatherClockWidgetProvider.applyTextClock() keeps the 420 design font size and moves the time row's top padding from design coordinate 300 up to 150. The digit ink now occupies about 21%/46% of card height at top/bottom (about 20%/46% in the original), with a clear gap to the forecast circles' top edge and only a short gap between the location row and the clock; occlusion is no longer avoided by shrinking the font size, and vc586's font-size restoration is not reverted.
- Verification: a fresh screenshot of the PHK110 preview page confirms that the clock, the location row, the weather area on the right and the bottom forecast row do not overlap; all four packages vc587/1.6.7-review-fix pass the gate with release signature 2850e82a… (232-key i18n, four-variant unit tests), and the four versioned APKs in dist/vc587 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc586] 1.6.6-preview-time-lime-size

### Fixes (feedback on vc585)
- The first card on the widget preview page, the "desktop digital clock", showed only the date and not the time: in off-screen RemoteViews neither TextClock nor an ordinary TextView has a window to attach to — the measured text had a value, and the size and color were normal, yet no glyph appeared in the bitmap (only the background remained). The preview now draws the current time into a text bitmap with Canvas, carried by an ImageView at the same position (new widget_preview_time); the launcher path is completely unchanged and still driven by TextClock itself.
- The Lime weather clock's large time was clearly smaller than in the original: LimeWeatherClockWidgetProvider.applyTextClock() called WidgetTextClock.fitSize(context, 420f, "00:00:00", 1740f * s), so the font measurement happened at the 420 design size while the width constraint used slot pixels already multiplied by the scale factor; the shrink factor was therefore divided by the scale factor one extra time and pushed down to the MIN_FACTOR (0.55) floor. The width constraint now also uses design coordinate 1740f, bringing the shrink factor back to 1.0.
- Verification: the first card on the PHK110 preview page shows 22:55:31 (previously only "December 4, Friday", the date and weekday); the Lime large-time ink height is 144px ≈ 420 design font size × 0.43 card-width ratio × 0.8 full glyph height (about 79px when the old calculation was pressed to the 0.55 factor, so the font size is restored by about 82%); the location row ink is 0.060 of card width, essentially matching the user's original 0.064.

## [vc585] 1.6.5-dial-rotation

### Fixes (continued feedback on vc584)
- Removed the extra golden second hand on the Autumn Tree clock: the second hand was introduced in vc584 and was not in the original design (vc581), and the user explicitly said "I did not ask for that". The hand is now deleted, along with all second-hand drawing code and its separate view.
- Fixed the Autumn Tree outer dial not rotating: to save power, vc582 had lowered the shared service ticker from every second to every 60 seconds, so the Autumn Tree card bitmap was no longer redrawn each second and the outer second dial (which since vc582 had also mistakenly used the minute angle) appeared completely static. The outer ring is back to vc581's original design second angle (6° per second, one revolution in 60 seconds) with the inner minute angle; the shared service resumes per-second ticks while "Autumn Tree is on screen and the display is on" and calls `AutumnTreeClockWidgetProvider.refreshTime()` to redraw the card bitmap, while the other widgets stay on the launcher's TextClock at the 60-second low frequency.
- Restored the 1-second drive that vc584 missed: `refreshTime()` returns to vc581's mature approach (700ms de-duplication, screenOn/ids checks); `scheduleFastTick()` restores setExact (degrading to set(RTC) when there is no exact-alarm permission) as a fallback.
- Verification: on PHK110, `dumpsys appwidget` shows the RemoteViews handle for Autumn Tree id=29 **changing every second** (5 samples, 5 different handles) and the shared service isForeground=true, showing that the card bitmap is redrawn every second and the outer dial rotates; the second hand is gone. All four packages vc585/1.6.5-dial-rotation pass the gate (release signature 2850e82a…, 232-key i18n, four-variant unit tests). Local commit only: not pushed, no tag, no Release.

## [vc584] 1.6.4-clock-regression

### Fixes
- Fixed the Autumn Tree clock widget disappearing entirely from the home screen (a regression from vc582): the root cause was that the second hand used a self-driven `ViewFlipper`, and `RemoteViews.setBoolean(id, "startFlipping", true)` looks for `startFlipping(boolean)`, whereas `ViewFlipper.startFlipping()` takes no arguments, so inflating on the launcher threw `RemoteViews$ActionException: view: android.widget.ViewFlipper doesn't have method: startFlipping(boolean)` and the whole card failed to render (device log `AppWidgetHostView: Error inflating RemoteViews`). The second hand is now a single ImageView refreshed by the app's 1-second alarm, with failure degradation kept (the card must render even without the second hand).
- Fixed the Lime weather clock's time font size being shrunk twice by system font scaling: vc583 changed all widgets' TextClock sizes to sp, but the Lime and Autumn Tree sizes are design sizes computed from slot pixels, so a second pass of system fontScale made them too small. `WidgetTextClock.apply()` (typographic size, sp) and `applyPx()` (design pixel size, px) are now separate: the desktop digital, weather and Coast Ticket widgets use sp to follow the system font, while Lime and Autumn Tree use px to keep the design proportions.
- Fixed the desktop digital clock's seconds being truncated into an ellipsis: `widget_text_clock` changed to `match_parent` for the full row width, so the trailing digits are no longer clipped by wrap_content in a narrow slot.
- Fixed the Autumn Tree clock's hour and minute digits overlapping into a blob: `WidgetTextClock` set the time format to the full `HH:mm:ss` by default, overriding the `HH`/`mm` declared in the Autumn Tree layout, so the hour position showed "20:39:23" and the minute position showed "39:23". `WidgetTextClock` now accepts a caller-specified format, with `HH` for the Autumn Tree hour and `mm` for the minute.
- Fixed the Autumn Tree clock's digits being offset from the dial: the dial first did `translate(-CLOCK_BLOCK_LEFT_X)` and then drew in the bitmap, so its center actually landed at design coordinate `DIAL_CX - CLOCK_BLOCK_LEFT_X`, while the `TextClock` is a separate view that does not take that translation; both now use the same base.
- Fixed the Autumn Tree second hand being invisible: it used to be a separate view (`ImageView`/`ViewFlipper`) in a different coordinate system from the dial in the bitmap, so it could never be aligned. The second hand is now drawn straight into the card bitmap, sharing the dial's coordinate system, clockwise at 6°/second; the 1-second fast tick redraws the card bitmap each second to drive the hand, consistent with the power-saving specification's rule that "the 1-second fast tick is used for dial-ring rotation".
- The RemoteViews payload per Autumn Tree update dropped from 60 second-hand frames to 1, making delivery more robust.
- Unit tests: the px→sp conversion guard from vc583 was removed (that conversion is no longer used), while WidgetWideSlotTest keeps its 12 cases.
- Verification: all four packages vc584/1.6.4-clock-regression pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); the four versioned APKs in dist/vc584 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc583] 1.6.3-clock-font-scale

### Fixes
- Fixed the time text of the five home-screen widgets being too large (about 18% larger) and inconsistent with the status bar and other widgets: the root cause was that vc582's `WidgetTextClock.apply` accepted a size with sp semantics but wrote it with `COMPLEX_UNIT_PX`, while callers had already multiplied the design pixels by density, in effect bypassing the system font scaling. The Nubia NX741J has `fontScale=0.85` and `density=3.25`, so text rendered at 100% of its size and came out 17.8% larger than the design.
- `WidgetTextClock.apply` now uses `COMPLEX_UNIT_SP`, so the system converts the size by the current font scale; a new pure function `WidgetTextClock.pxToSp()` lets the Lime weather clock and Autumn Tree clock, which are computed in design pixels, convert before passing the size. The desktop digital clock, weather clock and Coast Ticket pass sp-semantic values directly.
- No behavior changes: the time is still driven by the launcher's own TextClock, the color and contrast correction logic is unchanged, and the power-saving strategy is unchanged.
- Unit tests: WidgetWideSlotTest gains 2 guard cases (px→sp identity at density=1, fallback for invalid density; the NX741J conversion at the measured density 3.25).
- Verification: all four packages vc583/1.6.3-clock-font-scale pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); the four versioned APKs in dist/vc583 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc582] 1.6.2-launcher-clock

### Optimization
- The time layer of the five home-screen widgets is now driven by the launcher process's native TextClock: it advances every second while visible and stops automatically when switched away or the screen is off, no longer relying on the app's per-second alarms or foreground service pushes; the status bar and the widgets read the same system clock, so there is no cumulative drift.
- Trade-offs confirmed by the user: TextClock cannot carry per-digit gradients, so the time uses a single color; the Autumn Tree outer ring became one revolution per minute, and the second hand uses the launcher's built-in 60-frame ViewFlipper, without waking the app every second.
- The five widgets' 1-second AlarmManager and per-second bitmap pushes were stopped; the refresh service drops to a 60-second low-frequency keep-alive, weather data still updates hourly/by callback, and the date refreshes with the static layer.
- New shared WidgetTextClock helper and format guard unit tests (24/12-hour conventions locked down); in the layout layer the desktop digital, weather and Coast Ticket widgets switched to TextClock, and Lime/Autumn Tree overlay a TextClock.
- Verification: all four packages vc582/1.6.2-launcher-clock pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); the four versioned APKs in dist/vc582 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc581] 1.6.1-diagnostic-raw

### Improvements
- Runtime diagnostics' device-parameter collection was upgraded from "only 4 fixed keys" to "keep the raw data for cross-checking": every widget dumps all AppWidget options key-values (sorted output, over-long values truncated), plus OPTION_APPWIDGET_SIZES (the full size list reported by the API 31+ launcher) and AppWidgetProviderInfo's minWidth/minHeight/resizeMode/targetCellWidth/Height, to trace where the difference between the reported 349×108 and the 333×184 in screenshots comes from.
- Device information additionally reads xdpi/ydpi/scaledDensity, fontScale, the current window pixels from getCurrentWindowMetrics, manufacturer/model/device/SDK, and the default launcher package name and version; a new filterSlotLines pure function with 2 unit tests (selecting only slot keys, safe on empty input).
- Background: vc580's slot-height correction was based on the difference between "333×184dp inferred from screenshots" and "349×108dp reported by diagnostics"; vc581 lets the user read the official SIZES and the raw options directly on the same device, so the inference can be confirmed or refuted before deciding whether to keep vc580.
- Verification: all four packages vc581/1.6.1-diagnostic-raw pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); the four packages in dist/vc581 are byte-identical. Local commit only: not pushed, no tag, no Release.

## [vc580] 1.6.0-slot-height-correct

### Fixes
- Fixed the home-screen widgets on Nubia NebulaAIOS (NX741J) being too wide overall with stretched, distorted text: the root cause was that the launcher-reported OPTION_APPWIDGET_MIN_HEIGHT=108dp is only the lower bound of the resizable range (MAX is 201dp), so the widget generated a card bitmap at 108dp and fitXY stretched it into the roughly 184dp card the launcher actually rendered, stretching it vertically by about 1.7× (the Lime/weather cards measured 333×184dp, ratio 1.81, against the reported slot 349×108dp, ratio 3.23).
- New shared pure function WidgetScaling.correctedHeight(): when the reported aspect ratio is > 2.5, the real height is inferred from a target ratio of 1.9 (only increasing, never decreasing), wired uniformly into sizeDp() for all five widgets (desktop digital / weather / Coast Ticket / Lime / Autumn Tree); normal slots such as PHK110's (346×165, ratio 2.10 ≤ 2.5) never trigger it, so their size and rendering change not at all.
- Unit tests: WidgetWideSlotTest grows to 12 cases (new guards for PHK110 zero change, NX741J 349×108→349×184, increase-only and degenerate input).
- Verification: all four packages vc580/1.6.0-slot-height-correct pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); the four versioned APKs in dist/vc580 are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc579] 1.5.9-card-bg-inset-fix

### Fixes
- The weather clock's purple card was lost (Nubia NebulaAIOS launcher): the card background was attached to the layout root's `android:background`, and that launcher does not draw the RemoteViews root background, so the deep purple gradient card did not show at all and the text sat directly on the bright wallpaper (in the NX741J screenshot the card area was entirely wallpaper cyan, whereas the same APK on PHK110 showed a purple gradient of 41,32,110 / 55,40,137). The card bitmap is now carried by the first child ImageView inside the root FrameLayout (22dp corners + #241D63→#3B2A91→#6D3FBE gradient + 1dp highlight stroke), with the content inset moved to the content layer; this is the same verified bitmap rendering path used by the desktop digital / Lime / Autumn Tree / Coast Ticket widgets.
- The Autumn Tree clock's flat cell no longer hugs the left edge: after vc578 reflowed with px=0, "14" and the dial sat only about 4.7dp from the card's left edge and looked cut off; an 8dp left inset was added (WidgetWideSlot.leftInsetPx), with the date still right-anchored.
- The desktop digital clock's glass card is drawn at the real slot pixels: it used to be rendered at "design width × scale" and then enlarged and cropped by centerCrop, losing the rounded corners and making the card wider than its content (on NX741J a 300×108dp card was stretched to 349×108dp); the card is now generated 1:1 for the slot.
- Unit tests: WidgetWideSlotTest grows to 9 cases (new leftInsetPx density conversion ≤, invalid-density fallback, never negative).
- Verification: all four packages vc579/1.5.9-card-bg-inset-fix pass the gate with release signature 2850e82a… (four-variant unit tests, 232-key i18n); dist/vc579 is archived per version with all four packages and checked byte by byte; PHK110 installation confirms zero regression on normal slots. Local commit only: not pushed, no tag, no Release.

## [vc578] 1.5.8-wide-slot-reflow

### Optimization
- Horizontal reflow for flat cells: based on the vc577 diagnostic package's measured data on NX741J (Nubia, 349×108dp, slot ratio 3.23), when the launcher-provided slot is clearly flatter than the widget design (wideFactor ≥ 1.34, shared predicate WidgetWideSlot), the Lime weather clock and Autumn Tree clock spread their content horizontally to fill the slot (left edge to the edge, the right-hand group to the right edge, coordinates linearly remapped and capped at 1.8), while font sizes still scale with slot height and do not distort; under a flat cell the weather clock enlarges its main time by the extra width (up to 1.3×, with column-width shrink protection retained). The Coast Ticket (1.317) and the desktop digital clock (1.217) stay below the threshold on NX741J and keep their original layout.
- Normal slots such as PHK110's (wideFactor ≈ 1.0~1.1) never trigger the reflow, and their rendering path is bit-identical to vc577; 8 WidgetWideSlotTest guards lock the measured NX741J/PHK110 values into unit tests to prevent threshold drift.
- Static bitmap cache keys bumped to v578 (Lime base, weather bits/time), so old caches do not leave a centered layout behind.
- Verification: the four packages pass the release signature gate (578/1.5.8-wide-slot-reflow, 2850e82a…, four-variant unit tests, 232-key i18n); the four versioned APKs in dist/vc578 are byte-identical to the build outputs; PHK110 confirms normal-slot rendering matches the baseline. Local commit only: not pushed, no tag, no Release.

## [vc577] 1.5.7-device-layout-report

### New (diagnostics)
- "Runtime diagnostics" gains a "device and slot parameters" output: screen resolution/density/light-dark theme/system language/measured font width, plus each added widget's real launcher slot (OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT) and the scaling parameters derived from the slot (sx, boost, sy, drawn width/height, vertical padding/overflow). This is for pinpointing cross-model layout problems (widgets too wide, text offset and shrunk) instead of inferring them from screenshots.
- New `DeviceLayoutReport` (collection only, no writes, no network), integrated into the existing runtime diagnostics JSON's `deviceLayout` field and available in the debug variant; new `DeviceLayoutReportTest` with 5 pure-logic guards (Coast Ticket padding in tall narrow slots, boost capped at 1.2, no enlargement in flat slots, Lime/Autumn Tree with the same slot but different heights, drawn width not exceeding the slot).
- Verification: the four packages pass the release signature gate (577/1.5.7-device-layout-report, 2850e82a…, four-variant unit tests, 232-key i18n); the four versioned APKs in `dist/vc577` are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc576] 1.5.6-battery-toggle-tint

### Fixes
- Fixed G17: after turning "status bar icons follow the time color" off and on again, the battery icon would not be tinted immediately and required another switch of the gradient style to take effect. The root cause was that the G22 snapshot repaint called `applyStatusIconGradient()` first, which overwrote `sStatusIconPaintedMembers` with the new rebuilt list, so "repaint the previous round's members" did not actually cover the real battery sub-view on screen.
- The switch receiver now saves the pre-toggle member snapshot into a local variable first and passes it explicitly to `repaintPaintedStatusIconRow()`; the repaint target is the identity-deduplicated union of "pre-toggle snapshot + this round's list", so old battery members are not swallowed by the new list.
- New `StatusIconRepaintTargets` pure function with 4 unit tests: old battery members kept, new members kept, empty old snapshot degrades safely, and deduplication by object identity ignoring null.
- Verification: the four packages pass the release signature gate (576/1.5.6-battery-toggle-tint, 2850e82a…, four-variant unit tests, 232-key i18n); the four versioned APKs in `dist/vc576` are byte-identical to the build outputs. PHK110 (ab8b3a49) modern debug off→on re-test: `SIC-TOG on=true prev=false`, `SIC-REPAINT members=7`, battery dirty 0→2; the status bar battery pixels changed from the system green `(9,187,27)` when off to the tinted band blend `(122,173,74)` when on. Local commit only: not pushed, no tag, no Release.

## [vc575] 1.5.5-place-one-city

### Fixes/optimization
- Reverse-geocoded places now uniformly show only "the finest prefecture-level city + any finer district/county": county-level cities (such as Yiwu) no longer appear as two cities ("Jinhua · Yiwu") but only as "Yiwu"; when there is a finer administrative level it is still shown as "Shenzhen · Longhua".
- New shared pure functions `PlaceNames.fromApi/fromCache/simplify`, unifying the conversion of traditional place names to simplified; the three weather widgets no longer each maintain inconsistent fallback replacement tables.
- The static bitmap cache keys of the Coast Ticket, Lime weather clock and weather clock bumped to v575 together, so old place-name caches stop showing.
- New `PlaceNamesTest` with 6 guards: county-level city, county-level city with district, Shenzhen district, fallback when there is no administrative level, old-cache normalization, and traditional/simplified conversion.
- Verification: the four packages pass the release signature gate (575/1.5.5-place-one-city, 2850e82a…, four-variant unit tests, 232-key i18n); the four versioned APKs in `dist/vc575` are byte-identical to the build outputs. Local commit only: not pushed, no tag, no Release.

## [vc574] 1.5.4-boost-cap-1.2

### Optimization
- The five widgets' vertical adaptation cap went from 1.6 to 1.2 (WidgetScaling.verticalBoost shared function, effective in one place): the remote user's model has slots closer to square than PHK110's, so the weather clock, Lime, Coast Ticket and desktop digital clock content enlarged by a boost of up to 1.6 looked overweight; after tightening, the content is about 11% smaller relative to the slot, while PHK110's former 1.22 → 1.2 is essentially unchanged. The Autumn Tree has no vertical enlargement and is unaffected.
- The guard assertions in WidgetScalingVerticalBoostTest / WeatherClockVerticalBoostTest were updated to the 1.2 cap accordingly.

## [vc573] 1.5.3-natural-digit-shape

### Fixes/optimization
- Desktop digital clock: digit glyphs keep their natural proportions and the "stretch horizontally to fill the slot" behavior (previously up to 1.9×) is gone. Wide slots (models with larger grid column widths) no longer show widened, overweight digits; the extra width becomes centered padding around the glyphs. Narrow slots keep the existing shrink protection, so the seconds are not pushed out of the widget.
- Background: a remote user reported that on his model "the widget is very wide and the picker has no name". Verification conclusion: slot sizes are pushed live by each phone's launcher in dp (OPTION_APPWIDGET_MIN_WIDTH/HEIGHT), and the code adapts proportionally by scale, so no per-resolution adaptation is needed; the root cause of "wide" was the horizontal stretching described above. The nameless picker entry is because that launcher reads the label (vc567 had already zeroed it as requested with a zero-width space), and it was confirmed to stay blank and unchanged.

## [vc572] 1.5.2-corner-clip-picker-names

### Fixes/optimization
- Autumn Tree clock: after compositing the whole card it is clipped to rounded corners as one — the background, the date and the rotating dial redrawn every second are all composited inside the same rounded path, so the tick marks no longer stick out past the card's rounded corners (vc570 had clipped only the background, leaving the dial drawn bare outside); the corner radius, the left-shifted 166 composition and the hour edge gap are unchanged.
- Widget picker: the five widgets' android:description changed from long descriptions to short names (Weather Clock / Coast Ticket / Lime Weather Clock / Autumn Tree Clock / Desktop Digital Clock), so the picker shows only the widget name and no longer the specific description; all of them reuse existing label strings, so 22 languages stay consistent automatically with no new keys.
- Also fixed the gate script's apksigner detection under Windows/Git Bash: the SDK ships only apksigner.bat and -x does not accept .bat, so a .bat fallback was added; previously the first run failed with "apksigner not found" after build-tools moved to 36.0.0.
- Device verification: PHK110 screenshots confirm the Autumn Tree tick marks are cut off at the top-left/bottom-left rounded corners and no longer stick out of the card; all five picker entries show only the short name; the four packages share the same signature 2850e82a…, 232-key i18n and all unit tests pass at 572; the four packages in dist/vc572 are byte-identical; local commit only, not pushed, no tag, no Release.

## [vc571] 1.5.1-adaptive-all-widgets

### Optimization
- Second version of the C-plan model adaptation is complete, with all five home-screen widgets now on the same slot adaptation mechanism:
  - WidgetScaling gains a shared pure function verticalBoost(widthDp, heightDp, designW, designH): it returns an enlargement factor (capped at 1.6) when the slot's aspect ratio is higher than the design's, and a constant 1 for flat slots; the weather clock now delegates to the shared function (behavior unchanged).
  - Coast Ticket: the whole ticket scales vertically by sy = sx × boost (the ticket background/sand/barcode/punch-hole heights and all vertical coordinates move with it), so tall slots are filled instead of leaving top and bottom padding; every bitmap cache key mixes in the boost (v571|bxx|).
  - Lime: the hourly rows scale proportionally around the circle center by k = 1 + (boost-1)×0.85 (circle/icons/hours/temperatures/dashed-line start move together), keeping the composition while filling the slot; cache key v568→v571.
  - Desktop digital clock: the glyph size grows with boost (boost passed in as a new applyTime parameter, shared with the preview); flat wide-bar slots stay as they are.
  - Autumn Tree and weather clock keep vc570's rounded mask and vertical enlargement.
- 5 new WidgetScalingVerticalBoostTest guard cases (tall 1.21, same ratio 1.0, 1.6 cap at the extreme, safe on invalid input, weather delegation consistent).
- The four packages pass the release signature gate (571/1.5.1-adaptive-all-widgets, 2850e82a…); PHK110 installation confirms no regression on normal slots for Lime/Autumn Tree and normal seconds; local commit only, not pushed, no tag, no Release.

## [vc570] 1.5.0-adaptive-relayout

### Optimization
- First version of the C-plan model adaptation (Autumn Tree + weather clock):
  - Autumn Tree: the background now carries its own anti-aliased rounded mask (radius = max(18, 28×density) px, converted with the slot density), so third-party launchers no longer show square corners touching the edge; ColorOS masking it a second time is harmless. The background cache key went v566→v570 and mixes in the corner density.
  - Weather clock: the card fills the real slot and the centered padding is gone; a new verticalBoost pure function scales the font size/icons/chart proportionally to the slot aspect ratio (cap 1.6, constant 1 for flat slots), removing the large emptiness of "content squeezed into the top half" in near-square slots; the horizontal width constraint is kept and the font still shrinks automatically when too wide.
  - 3 new WeatherClockVerticalBoostTest guard cases (tall slot 1.21, same ratio 1.0, 1.6 cap at the extreme).
- The four packages pass the release signature gate (570/1.5.0-adaptive-relayout, 2850e82a…, 121+ unit tests); PHK110 installation confirms the Autumn Tree corners take effect and no regression on normal Lime/Autumn Tree slots; the second version of the C plan (Coast Ticket/Lime/desktop digital clock) is still to come.
- Local commit only: not pushed, no tag, no Release.

## [vc569] 1.4.5-widget-labels-hidden

### Optimization
- Per the EditHere annotations (① delete "Coast Ticket" ② delete all widget names on the home screen): the Manifest android:label of the four widget receivers (weather clock / Coast Ticket / Lime weather clock / Autumn Tree clock) now all point to the existing zero-width-space resource widget_desktop_label (the desktop digital clock already did this). The preview names on the settings page, the WeatherWidgetActivity title and the LSPosed module name are unaffected.
- PHK110 (ab8b3a49) shows the effect immediately after installing vc569: the names under the Lime/Autumn Tree widgets disappear, and the launcher re-reads provider labels automatically after updating the package, with no need to re-add them; the Coast Ticket/weather clock had no visible instance on the launcher.
- The four packages pass the release signature gate (569/1.4.5-widget-labels-hidden, 2850e82a…); local commit only, not pushed, no tag, no Release.

## [vc568] 1.4.4-lime-dots-to-edge

### Fixes
- The Lime hourly dotted line could not reach the card's bottom edge: the root cause was that the static bitmap covered only the proportional design-canvas area, the root layout's bottom padding exposed the background, and the dotted line was clipped at the bitmap edge. vc568 draws the background over the full real slot w×h (18dp corners converted proportionally), translates the design content to center it, and zeroes the root layout padding; the dotted line's end point is computed dynamically from the visible card bottom edge ((h-py)/s-6), with the dot count adapting.
- The dynamic time layer and the static layer use the same translate/scale transform, avoiding misalignment between the two.
- Static-layer cache key v567→v568; the four packages pass the release signature gate (568/1.4.4-lime-dots-to-edge, 2850e82a…); a pixel scan on PHK110 (ab8b3a49) confirms the last dotted point at y≈748 and the card bottom edge at y=750; local commit only, not pushed, no tag, no Release.

## [vc567] 1.4.3-lime-hourly-scale

### Optimization
- Following the EditHere annotations (overall a bit larger / temperature aligned to the center of the time above / the dotted line does not reach the edge), the Lime hourly forecast row was adjusted: circle radius 140→158, hourly icon 150→170 and moved up to align with the circle center, hour font size 54→60, temperature font size 68→74, timeline weight 6→7.
- New textInkCenter: both the hour and the temperature are horizontally centered by their actual ink bounding box, fixing the visual offset of "24°" caused by the degree symbol.
- Static-layer cache key v560→v567; the four packages pass the release signature gate (567/1.4.3-lime-hourly-scale, 2850e82a…); device screenshots confirm the enlargement and alignment take effect (reaching the bottom edge was completed in vc568).

## [vc566] 1.4.2-autumn-dial-left-half-again

### Optimization
- Following the user's "move another half of the 19's left-edge distance to the left", the clock block was shifted left again: cumulative translation 108+58=166 design px (half of vc565's 19 left edge ≈116 is 58). Connected-component measurement on the device shows the "19" left edge moving from design x≈116 to ≈64.
- The hour is moved right by 60 on its own, while the minute and the golden read point stay anchored to the read window; the hour/minute ink spans 64–285 / 354–504 with a gap of about 69 design px, so there is no collision. The date and the full background fill are unaffected.
- Static-layer cache key v565→v566; the four packages pass the release signature gate (566/1.4.2-autumn-dial-left-half-again, 2850e82a…); PHK110 (ab8b3a49) modern debug installation screenshot confirms; local commit only, not pushed, no tag, no Release.

## [vc565] 1.4.1-autumn-dial-left-half

### Optimization
- Following another correction from the user: the entire clock block (double-ring dial + golden read point + hour/minute digits) was translated left by 108 design px, that is, half of the previous version's distance from the "19" left edge to the widget's left edge (≈217); after the translation the hour ink moves from design x≈217 to ≈116, and the dial center moves from 112 to about 4, so the double ring is cut by the left edge at roughly half, matching the reference composition.
- vc564's separate 60 shift of the hour is kept: the hour still leaves a gap to the left edge and does not collide with the minute (measured hour/minute ink 116–337 / 413–554, gap about 76 design px). The date and the full background fill are unaffected.
- Static-layer cache key v564→v565; the four packages pass the release signature gate (565/1.4.1-autumn-dial-left-half, 2850e82a…); PHK110 (ab8b3a49) modern debug installation screenshot confirms the half-exposed dial and the hour gap; local commit only, not pushed, no tag, no Release.

## [vc564] 1.4.0-autumn-dial-half

### Fixes
- Reverted vc563's 150 design px rightward shift of the whole clock block: the dial returns to the vc562/reference composition, with the outer ring's left half hidden behind the widget edge and only about half exposed; the date, the full background fill and the four rounded corners are unaffected.
- Kept "a gap between the hour digits and the left edge": only the hour is moved right by 60 design px (HOUR_GAP_X), while the minute and the golden read point stay anchored to the original dial read window; vc563 measured that a 120 shift squeezes the hour and minute together, so it was reduced to 60.
- Static-layer cache key v563→v564; connected-component measurement on the device: hour ink design x≈217–436, minute starting at ≈528, a gap of about 92 design px, with the hour's left edge about 57 to the right of vc562's 160.
- The four packages pass the release signature gate (564/1.4.0-autumn-dial-half, 2850e82a…); PHK110 (ab8b3a49) modern debug installation screenshot confirms the half-clipped dial and the hour gap; local commit only, not pushed, no tag, no Release.

## [vc563] 1.3.99-autumn-clock-gap

### Optimization
- Autumn Tree clock: the entire clock block (double-ring dial + golden read point + hour/minute digits) was translated 150 design px toward the widget's interior, leaving a gap between the "17" digits and the left edge instead of hugging it; the outer ring's left bleed composition is kept; the date and background are unchanged.
- The full-bleed background with four rounded corners (vc562) is unchanged.

## 1.3.98-autumn-corner-fix (vc562)

- After re-checking vc561, the remaining issues were corrected: vc561's edge-pixel extension sampled anti-aliased semi-transparent pixels in the canvas's rounded-corner area, which after scaling produced light gray wedges, dark lines and stair-steps at the corners. vc562 switched to layered rendering: the background (sky gradient + snow) is drawn over the full slot at w×h, while the date layer and the dynamic dial/time still scale proportionally to the design canvas and stay centered, with no edge stitching at all; the root background fallback is now transparent.
- Autumn Tree cache keys split: background layer `v562|bg|w|h` (rebuilt only when the size changes), date layer `v562|date|cw|ch|font fingerprint|date|weekday`; the version was raised to versionCode=562 / versionName=1.3.98-autumn-corner-fix.
- Verification: the PHK110 (ab8b3a49) modern debug installation screenshot confirms the four rounded corners are complete, the left and right edges are continuous with the canvas, and there are no dark lines/wedges/stair-steps; the four packages pass the release signature gate (562/1.3.98-autumn-corner-fix, 2850e82a…, all-variant unit tests, 232-key i18n); local commit only, not pushed, no tag, no Release.

This project follows semantic versioning. The version string format is `versionCode-versionName`, corresponding to the Release tag in the LSPosed module repository.

## 1.3.97-autumn-edge-fix (vc561)

- Fixed the deep purple-black edges on the left and right sides of the Autumn Tree clock home-screen widget: after vc559's unified proportional scaling the canvas was centered with padding, exposing the layout root background #241426 as black edges. From vc561 the rendered output is a bitmap that fills the entire slot; pixels from the inner edge of the canvas (avoiding the transparent rounded-corner area) are stretched horizontally/vertically to fill the padding, the corners use the corresponding corner pixels, and the root layout no longer sets padding; the canvas composition, dial, time and date positions are exactly as in vc560.
- Autumn Tree static-layer cache key v560→v561; the version was raised to versionCode=561 / versionName=1.3.97-autumn-edge-fix.
- Verification: the four packages pass the release signature gate (561/1.3.97-autumn-edge-fix, 2850e82a…, all-variant unit tests, 232-key i18n); the PHK110 (ab8b3a49) modern debug installation screenshot confirms the left and right edge pixels are continuous with the canvas (left #3D2939→canvas deep purple, right #DD9C8B→canvas sunset, bottom #888596 snow gray) and the black edges are gone; local commit only, not pushed, no tag, no Release.

## 1.3.96-font-adaptive (vc560)

- Font-style adaptation for the five home-screen widgets: a new shared utility WidgetTextFit (measure the glyph width → scale the font size down when it exceeds the slot, minimum 55%); on the Coast Ticket the large time, place badge, date, festival, humidity and wind speed, secondary-ticket temperature and weather, and hourly rows are all constrained by the slot; the Lime temperature and weather row and the hourly text are constrained by the design width, and the large-time scaling now goes through a unified pure function; the Autumn Tree date/weekday, hour, minute and dial labels shrink by measurement; the desktop digital clock and weather clock cache keys mix in the font fingerprint.
- All-widget bitmap cache key v559→v560; the Lime/Autumn Tree static-layer cache keys mix in the font fingerprint, so after switching font styles the old cache is invalidated automatically and redrawn with the new glyphs.
- 3 new WidgetTextFitTest pure-function unit tests; the four packages vc560/1.3.96-font-adaptive pass the gate with release signature 2850e82a… (all-variant unit tests, 232-key i18n).

## vc559 (2026-12-03) — unified proportional adaptive scaling for the five home-screen widgets

- New `WidgetScaling` unified scaling pure functions and unit tests: all five home-screen widgets scale proportionally by `min(width/designW, height/designH)`, and the extra space is centered through the root layout's `setViewPadding` instead of stretching width and height separately.
- Coast Ticket: removed the API31 `setViewLayoutMargin` dependency and switched to API16+ `setViewPadding` for dynamic positioning; the static-layer cache keys for the time, secondary ticket, barcode, sand and so on were bumped to v559 to avoid reusing old stretched bitmaps.
- Lime weather clock and Autumn Tree clock: the static canvas and the dynamic time use the same proportional factor, with the root layout centered and padded; cache keys bumped to v559.
- Desktop digital clock and weather clock: design canvases fixed at 250×90dp / 320×150dp, with the font size, date bitmap, weather bitmap and chart scaled by the same factor; the weather static bitmap and refresh icon cache keys were bumped to v559.
- Second-level refresh, 700ms de-duplication, screen-on fast alarm, the 15-minute watchdog, the power-saving widget list and the shared service activity checks are all unchanged.
- The version was raised to versionCode=559 / versionName=1.3.95-widget-adaptive.
- Verification: the four packages pass the release signature gate (559/1.3.95-widget-adaptive, 2850e82a…, 424+ unit tests, 232-key i18n); PHK110 (ab8b3a49) was installed modern release→debug and versionCode=559 verified, two launcher frames 12:40:18→22 kept the digits in sync with the Coast Ticket seconds, and the same-source previews of all five widgets showed no overlap or squeezing; as chosen by the user, 65DUBAJFWKWSVGXS was not connected this round, and the second primary test device has not yet been verified.

## vc558 (2026-12-03) — time suffix restored to the classic style

- Per user feedback, vc557's "short date fill" default was withdrawn: the suffix no longer appends the year-month-day (e.g. "Thu · 12/03") and returns to the classic "space + weekday/time period" style, with the status bar showing only the time and the suffix itself.
- The short-date fill branch was deleted; the Secure key `coloros_clock_seconds_mark_layout` now keeps only 0=classic, 1=right-side shim (experimental), with classic still the default. Measurement showed that neither mode brings the icons closer to the suffix: the blank space lies in the icon area outside ColorOS's fixed clock slot, which in-slot layout cannot reach — this is system layout behavior.
- The version was raised to versionCode=558 / versionName=1.3.94-suffix-classic; the four packages pass the release signature 2850e82a… gate (424+ unit tests, 232-key i18n); modern debug/release were installed on both devices, the Secure key was null, the WRITE log showed the classic suffix, and debug was kept in the end. Local commit only, not pushed, no tag, no Release.

## vc557 (2026-12-03) — time suffix fills the fixed clock slot

- Fixed the large blank space between the suffix and the status bar icons after enabling "time suffix (weekday / time period)": the ColorOS clock slot has a fixed width that cannot shrink (vc285 once made the clock disappear), so a short date is appended after the suffix (e.g. "Thu · 12/03") to fill the slot.
- The suffix layout default changed to "short date fill"; the classic space and right-side shim modes are kept and can be switched through the Secure key `coloros_clock_seconds_mark_layout` (0/1/2), which was also added to the Secure listener so an external direct write immediately redraws the clock.
- New suffix-layout pure-function unit tests and a default-layout regression assertion.
- Pixel measurement on a device (65DUBAJFWKWSVGXS): in classic mode the suffix's right edge is about 67px from the notification capsule, in fill mode about 21px; three frames have identical clock left/right edges (69/423), the clock does not disappear and the icons do not jitter.
- The four packages have versionCode=557 / versionName=1.3.93-suffix-fill and pass the release signature 2850e82a… gate; local commit only, not pushed, no tag, no Release.

## vc555 (2026-12-02) — build and release audit fixes

- Build gate: `app/build.gradle.kts` was raised to versionCode 555 / versionName 1.3.91-audit-fixes; all four variants (modern/legacy × debug/release) are forced to use the release signature, and the configuration phase fails immediately when any `RELEASE_*` environment variable is missing, so unsigned packages are no longer produced.
- Four-package gate: new `tools/verify_four_packages.sh` that runs the four assembles, the four unit-test tasks, the i18n check, and the versionCode/versionName plus aapt/apksigner release-signature fingerprint verification of the four APKs in one go; both CI and the tag workflow call the same script.
- Release safety: `tools/create_release.py` is now parameter-driven and requires `--tag --apk --body` together with an explicit `--confirm` or `--dry-run`; before publishing it verifies the tag against the APK's actual version and signing-certificate fingerprint, and the old tag/old absolute APK paths were removed.
- Test coverage: `WidgetLayoutCompatibilityTest` now covers all `widget_*.xml` files via glob, explicitly including the desktop digital, Autumn Tree, Coast Ticket, Lime weather and weather clock layouts.
- Tool portability: `tools/check_i18n.py` pins the 22 locale directories and reads the row count from the README's real feature table; `tools/regression_tint.sh` and `tools/gen_icon.py` no longer contain hard-coded absolute paths or a placeholder SERIAL.
- Documentation: the README was synced to the current version and gate description, and the power-saving specification was updated to vc555's current state.

## vc554 (2026-12-02) — preview toolbar final polish

- When refreshing weather the status text now reads "Refreshing weather…", and the location text is used only while locating.
- "Updated at" now uses the actual weather fetch time instead of the location time.
- Weather errors show only a localized friendly message; the status area keeps a fixed two-line height, so errors do not push the fixed top area taller.
- The toolbar background, stroke and divider now follow the system theme as well; the buttons gained a press ripple.
- New pure functions and unit tests covering WCAG contrast and the three-state colors; the obsolete previewAccent() was cleaned up.

## vc553 (2026-12-02) — adaptive tinting for toolbar icons

- The toolbar's back, location and refresh icons now take their colors from theme attributes and follow the system light/dark theme.
- Icons and text both go through the project's WCAG contrast correction, reaching at least 3:1 against the toolbar background; the pressed state is raised to 4.5:1 and the disabled state is semi-transparent.
- A ColorStateList carries the default/pressed/disabled states, switching color automatically as the button state changes.

## vc552 (2026-12-02) — preview page toolbar sections

- The three separate buttons at the top of the widget preview page were merged into one integrated toolbar: the back section, get location and refresh weather are separated by thin dividers.
- The refresh section uses a light teal accent, keeping the three entry points (back, location, refresh) and the original retry logic.

## vc551 (2026-12-02) — preview buttons and weather retry

- The top buttons of the widget preview page were rearranged: a back icon button was added on the left, and the get location / refresh weather buttons were unified into capsule styling.
- The top button area respects the status bar safe area, so it is not covered by the status bar and left unclickable.
- When refreshing weather fails it retries automatically twice, showing progress during the retries, and only then shows the failure reason.

## vc550 (2026-12-02) — settings page and preview page cleanup

- The status bar time bold switch now defaults to off.
- The "status bar time recognition name" settings card, the auto detection, the custom rule configuration and the related broadcasts/wording were removed; built-in clock recognition is unchanged.
- Widget preview page: the buttons and "updated at" are pinned to the top, the widget name is centered, the "Widget Preview" title is removed, the buttons use the same color as the other settings buttons; the Autumn Tree preview is clipped with 28dp rounded corners like the home-screen widget.

## vc549 (2026-12-02) — Coast Ticket added to the widget preview with names labeled

- The widget preview page gains a Coast Ticket preview slot, rendered from the same source via CoastTicketWidgetProvider.buildViews.
- All five previews — digital clock, weather clock, Coast Ticket, Lime weather clock, Autumn Tree clock — show their names; the names are used only on the preview page, and the home-screen widget labels are unchanged.

## vc548 (2026-12-02) — fixed data validity of the screen-off standby power test

- The standby continuation segment now schedules only the next phase's alarm, so a repeated alarm no longer accumulates duration again.
- <code>interactive=false</code> in the phase snapshot now also counts as screen-off evidence, so the test no longer relies only on the SCREEN_OFF broadcast.
- When tinting is requested to turn off but does not actually take effect, <code>tint_apply_failed</code> is written and the summary is judged invalid directly, avoiding pollution of the A/B data.
- The power-saving specification, unit tests and four-package gate were updated together; the existing screen-on standby and real-usage mode judgments are unchanged.

## vc547 (2026-12-02) — screen-off standby mode added to the power-drain test

- The power-drain test card on the settings page gains "screen-off standby power test", an A/B comparison across a tinted segment and an untinted segment with the screen off, 240 minutes per segment by default.
- At the end of a segment one precise alarm switches the phase and a second alarm ends it; SCREEN_OFF / SCREEN_ON snapshots are recorded, and the validity judgment no longer requires the screen to be on but does require screen-off evidence.
- The existing screen-on standby and real-usage mode judgments are unchanged; the 22-language strings, power-saving specification, unit tests and four-package gate were completed together.

## v1.3.2 (stable release vc355 / 2026-11-19) — fixed false update prompt for the modern package

> Version relationship: stable versionCode **355** / versionName **1.3.2** (the modern build is `1.3.2-api102`). The previous stable release was v1.3.1 (vc354). This version only fixes the update check and contains no feature changes.

### Fixes

- **False update prompt**: the modern package's version name carries an `-api102` suffix, and the old comparison logic parsed the third segment `1-api102` as 0, so an installed 1.3.1 still prompted "New version 1.3.1 found". The comparison now strips the `-` / `+` suffix and the `v` prefix first, and numeric segments take only their leading digits; a new regression test covers `1.3.1` and `1.3.1-api102`.

### Upgrade notes

- The v1.3.1 stable release can be installed over directly; the signing certificate is unchanged and the SHA-256 is still `2850e82a5c4e001eb19e1d4d340bfaca049ebea1abc4f1940c02c8065137b82e`.
