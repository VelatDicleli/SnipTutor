# Personal Coach — Initial Release Plan

1. Voice follow-up: open Android speech recognition (Turkish) from the card.
   Pause narration while listening and resume if cancelled. Send the recognized
   text only as a follow-up question for the active session's solution. Never
   keep an always-on microphone.
2. Teaching marks: normalized line, highlight, and oval overlays for JPEG
   captures; single-occurrence word bounding boxes for OCR captures. Strip mark
   commands from display/copied text. Show marks temporarily at actual audio
   playback start when voice is enabled, or on line completion when muted.
3. Student memory: off by default. Count only student-reported difficulties
   under fixed topic labels. Include ranked topic names in subsequent prompts
   for targeted checks/examples. Inspect and clear from Settings. Never store
   questions, audio, or screenshots.
4. Verification: stream splitting, invalid coordinates, topic count bounds,
   prompt composition, security checks, and existing unit tests; debug APK
   build. On-device checks for voice ask/cancel, replay, positioning, screen
   rotation, and card dismissal.

Limitations: Android speech recognition may use the network. Teaching marks are
anchored to the selected screen region and do not track underlying page scroll.
