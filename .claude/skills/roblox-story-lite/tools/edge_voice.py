# edge_voice.py — free Microsoft Edge neural voice with word times (used by voice.mjs).
#   uv run --with edge-tts python tools/edge_voice.py <voice> <rate> <pitch> <out.mp3> <out.json>  (text on stdin)
import sys, json, asyncio, edge_tts
voice, rate, pitch, out_mp3, out_json = sys.argv[1:6]
text = sys.stdin.read().strip()
async def main():
    c = edge_tts.Communicate(text, voice, rate=rate, pitch=pitch, boundary="WordBoundary")
    words = []
    with open(out_mp3, "wb") as f:
        async for ch in c.stream():
            if ch["type"] == "audio": f.write(ch["data"])
            elif ch["type"] == "WordBoundary": words.append({"w": ch["text"], "t": ch["offset"] / 1e7, "e": (ch["offset"] + ch["duration"]) / 1e7})
    json.dump(words, open(out_json, "w"))
asyncio.run(main())
