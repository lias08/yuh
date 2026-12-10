---
name: roblox-story
description: (Free starter version) One sentence to a finished Roblox-style "In this town" story Short (9:16, 30-90 s) - blocky avatars with expressive faces, real places, the story's things on screen on their word, word-by-word captions, a free voice, music and sound made in code. Own three.js engine rendered frame-exact on your computer (Playwright + ffmpeg). No Roblox Studio, no Blender, no AI video. Use when someone asks for a Roblox short, an "In this town / In this world" story, a Roblox story video, or says "use the roblox story skill".
---

# Roblox Story (free starter): one sentence → a finished Short

This is the free starter version. The full skill (3D furniture, cars and buildings, all props, the ElevenLabs voice, the judge and every update) is in the AI Creator Engine community: erikkos.com

The person gives you an idea ("in this town, lying makes you shorter", or just "make me a roblox story").
You write `stories/<name>/story.json`, run ONE command, look at the contact sheet, fix, and hand over the mp4.
`SKILL` = this folder. Never ask questions unless the request is empty; pick and go. Show the script while it renders.

## 0. Setup (first time only, ~3 min)
```bash
cd SKILL && npm install && npx playwright install chromium
```
Also needs `ffmpeg` and `uv` (Mac: `brew install ffmpeg uv`; Windows: `winget install ffmpeg astral-sh.uv`).
uv runs the free voice and the sound mixer; nothing else to install.

## 1. Write the story (read references/STORY.md first: the shape every hit uses)
45-60 s ≈ 150-200 words, ~16 lines. The shape:
1. **The rule, flat, line 1.** "In this town, every time someone says thank you, you float an inch off the ground."
2. **How it works**, with a number. "One thank you, you hover. A hundred, you live on the ceiling."
3. **Three proofs, named people, each a picture.** Mom the nurse hasn't touched the floor in six years. The firefighters sleep on the roof. Grandma is tied to the mailbox.
4. **"Me?"** The narrator is the exception. "Nobody has ever thanked me. Not once."
5. **An event** breaks the routine (the wind came / a card fell / the siren and the door was locked).
6. **Quick escalation with numbers.**
7. **The twist reframes the rule** (wholesome or creepy), and **the last line is a short punch**, often a callback: "I'm writing this from the moon."
Every line must name something you can SHOW. If you can't say what's on screen for a line, rewrite the line.
Original stories only. Kid-safe: no gore, no swearing, nothing gross for its own sake.

## 2. Plan the shots (this is what makes it look like the hits)
Each line gets 1-3 shots, a new one every ~1.4 s, cut ON the word (`"on": "word"`). Mix: ~45% `close`/`face`,
~25% `insert`/`sign` (the line's noun alone, big), ~20% `medium`/`two`/`group`, ~10% `wide`/`low` (a new place, or scale).
- **The noun on its word:** "a card falls" → `insert` card with `fall`; "cookies" → grandma `hold`s cookies; "fire station" → `sign`.
- **The rule visible on the body**, changing ON SCREEN: `set` traits (`size`, `neck`, `float`, `head`, `belly`, `look`, `red`) on the shot where it happens; `poof` for magic; `over` for slow changes.
- **Faces change every shot** (25 expressions). Reactions get a `close`. Shock/fear → `face` or `close`.
- **Opening shot = the rule happening** (someone floating, a giant neck), never people standing around.
- First shot in a new place: `wide`, `medium` or a `sign` of the place.
- Floating labels sell numbers: `"label": "+$1,000"`, `"0 THANKS"`, `"-30%"`.
Full field list: references/FORMAT.md. Worked example: `stories/thank-you/story.json`.

## 3. Make it
```bash
node tools/make.mjs stories/<name>                          # free voice (Microsoft Edge neural, no key)
node tools/make.mjs stories/<name> --draft                  # 540p, 4x faster, to check timing first
```
It runs: check (errors stop it, TIPs don't) → voice + word times → contact sheet → picture → music/SFX mix → `out/<name>.mp4`.
A 45 s video renders in ~1-2 min on an M1. Run it in the background with a log if your tool time limit is short.
Free voices: `--voice en-US-AndrewMultilingualNeural` (default, natural young guy), `en-US-BrianMultilingualNeural`,
`en-US-EmmaMultilingualNeural`, `en-US-AnaNeural` (a kid). `--rate +12%` default; 180-230 words/min is the target.

## 4. Check before you hand it over (never skip)
`make` prints a QA list (every 0.1 s: a face out of frame, a person less than a third in shot, a head cut at the top, a face sitting
low in the frame, a label off the edge). Fix each QA line in story.json (`at`, `pos`, `frame`, `cam`, `orbit`) and re-run
`node tools/render.mjs stories/<name> qa` until it says `QA clean`.
Open `out/sheet.jpg` (one frame per shot) and look at every frame. Then check the moments that changed with
`node tools/render.mjs stories/<name> stills 3.5,7.2 --res=540`. Fix story.json and re-run. Check for:
- the line's noun or action is on screen at its word (not people standing)
- faces fill the frame in close-ups; nobody's head is cut off; nothing clips through anything
- the rule change happens on screen (growing, floating, poof), framed so you see it
- captions readable, never over a face; numbers and key words yellow (`keys` in story.json)
- the first 2 seconds already show the rule; the last shot lands the punchline
Tell the person what you caught and fixed. Then give them `out/<name>.mp4`.


## Models, acting and camera (built in)
- **Things and places** are built in code (simple blocky shapes). The full skill adds real 3D furniture, cars and buildings.
- **Acting:** a shot with no `do` gets a gesture that fits each character's face (hands on hips, arms crossed, fists, hands up, and so on). Set `"gesture": false` on a shot to turn this off.
- **Camera:** shocked, scared or angry close-ups punch in, and a face change inside a shot (`faceSeq`) gets a blink, a head jolt and a punch-in. A new place opens with a whip-pan and a stronger push-in. Turn these off with `"punch": false` or `"whip": false`.

## Rules learned the hard way
- Use only this engine's renderer. No image generators, no other 3D apps.
- Don't fight the TIPs; they're advice. ERRORs must be fixed (unknown cast name, cut word not in the line...).
- Unknown things show as a labelled crate: pick from the built-in list in FORMAT.md, or use a `sign`.
- One render at a time (each uses a browser on the GPU).

## Sound rules (Erik, hard rules — breaking any of these makes the video annoying to watch)
- **No sound on cuts or transitions.** No tick, click, whoosh or swish when the shot changes.
- **No sound on text.** Nothing when a caption, title, card, label or sticker appears.
- **Nothing that sounds like a gunshot.** Hits, shakes, landings, falls, doors and impacts get no noise "crack" and no sharp bang. If an impact needs a sound, use a soft cartoon "bonk": a short low sine sweep (~320 Hz falling, 0.25 s, no noise), quieter than the voice.
- **No clicky percussion in generated music.** No hi-hat, shaker or noise bursts on the beat; they read as clicking.
- **Every sound and note fades in (≥4 ms) and out (≥25 ms).** A note or effect that stops mid-wave makes a click.
- **Check before handing over, without playing sound on Erik's Mac:** use ffmpeg/numpy to look for sharp high-frequency spikes at cut times and at every effect cue. The only spikes left should be the voice's own consonants. No effect may be louder than the voice.
- **Ask Erik before adding any new kind of sound effect.**
