# Native interaction acceptance

Use this checklist on Android and iPhone before release. Include a small screen, a larger screen, French, English and Arabic, and the largest accessibility text settings.

## Navigation and scrolling

- Switch tabs and return to a long history or dashboard. Check the position and selection.
- Scroll rapidly through long vehicle and service lists. Check for dropped frames, unexpected jumps and clipped content.
- Open and dismiss sheets with the close action, system back where available, and drag gestures.
- Check that navigation remains usable with reduced motion enabled.
- Use TalkBack and VoiceOver to navigate buttons, switches, status labels and history rows.

## Typing

- Enter and edit every vehicle and service field with the keyboard open. Check Next, Done, scrolling to the focused field and dismissal.
- Verify the date picker opens from its full control and retains the selected day.
- Try numeric and decimal keyboards, Arabic digits, invalid values and corrections.
- Rotate where supported, increase text size and verify that actions remain reachable.
- Test account entry and reminder thresholds with the keyboard visible.

## Measurement

Use Android Studio system traces and Xcode Instruments on representative devices with large sample histories. Check frame timing during flings and navigation, input latency while typing and memory after repeated tab changes. Record device, OS, dataset and results. Source changes and unit tests alone cannot establish smoothness on hardware.
