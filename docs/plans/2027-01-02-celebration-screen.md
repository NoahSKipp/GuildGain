# Celebration screen after posting

A full-screen "Nicely done" shown after posting today's day, from Home or a challenge page.
App only, no server change.

## Decisions
- Yesterday's posts (from the recap) get no celebration.
- Streak, place and percent are fetched after the post. Anything that fails to load is left out.
- Week dots show the days of this week covered by the current streak.
- With animations turned off on the phone, the screen is shown still.

## Steps
- [x] `ui/feed/CelebrationLogic.kt` with `CelebrationTest.kt` (check: unit tests)
- [x] `FinishDayViewModel` publishes the celebration (check: `FinishDayViewModelTest`)
- [x] `ui/feed/CelebrationScreen.kt`, shown from Home and the challenge page, "See my post" opens it (check: release build)
- [ ] Full unit tests (228 pass) and install on the emulator (not done: no emulator running)
