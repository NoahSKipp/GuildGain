# Challenge card redesign

Agreed from drawings. Applies to every challenge's detail page. App only.

Card: sport and status pills with the prize opposite; today's day, count and bar; log button;
race with member icons (close ones overlap, four or more become two and "+N"); a folded
"Details" with the description, win rule and Leave.

- [x] 1. Logic with tests (`ChallengeCardLogicTest`): log button, prize label, target by today,
      grouping of icons, splitting an amount from its unit.
- [x] 2. New card in `ChallengeCard.kt`; two-player card gets the same top, button and fold.
- [x] 3. All tests pass and the release build installs. User checks the screens.

## Choices made while building

- The server does not send "target by today", so the app works it out from the challenge's rules.
- No daily or weekly quota: no today block; the race comes first and its numbers keep their unit.
- The race is headed "This year", "Race to goal" or "Race". No goal means no grey fill.
- The fold is always called "Details", not "Description" (changed after the first build, on request).
- Two-player card keeps its face-off, series score and momentum bar.
- A `ChallengeCardTest` file already existed; mine is `ChallengeCardLogicTest`.
- Checked on the emulator: a year challenge, a challenge with a goal, two without one.
  Not seen on screen: two-player, completed, upcoming, not joined, light theme.
