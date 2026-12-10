"""The upload page: pick your photo and a video, press Swap, download the result.

  python app.py            -> open http://127.0.0.1:7860
  python app.py --share    -> also prints a public link (use it on your phone)
"""

import argparse
import os
import tempfile
import time

import gradio as gr

from faceswap import DEFAULT_MODEL_DIR, FaceSwapper

swapper = None


def run(photo, video, who, sharpen, quick, progress=gr.Progress()):
    if not photo:
        raise gr.Error("Add your face photo first.")
    if not video:
        raise gr.Error("Add a video first.")
    out = os.path.join(tempfile.mkdtemp(), f"faceswap_{int(time.time())}.mp4")
    started = time.time()

    def report(done, total):
        if total:
            progress(done / total, desc=f"Frame {done} of {total}")

    try:
        info = swapper.swap_video(
            photo,
            video,
            out,
            only_biggest=(who == "Only the biggest face"),
            sharpen=sharpen,
            max_seconds=5 if quick else None,
            progress=report,
        )
    except ValueError as e:
        raise gr.Error(str(e))
    took = time.time() - started
    note = f"Done in {took:.0f} s: {info['frames']} frames, a face was found in {info['frames_with_faces']}."
    if info["frames_with_faces"] == 0:
        note += " No faces were found in the video, so nothing changed."
    return out, note


def build():
    with gr.Blocks(title="Face Swap") as demo:
        gr.Markdown("# Face Swap\nYour photo + a video = the video with your face. For personal use only.")
        with gr.Row():
            photo = gr.Image(type="filepath", label="1. Your face photo (clear, facing the camera)")
            video = gr.Video(label="2. The video", sources=["upload"])
        who = gr.Radio(
            ["Everyone in the video", "Only the biggest face"],
            value="Only the biggest face",
            label="Whose face to replace",
        )
        sharpen = gr.Checkbox(value=True, label="Sharpen the face (better quality, about 2x slower)")
        quick = gr.Checkbox(value=True, label="Quick test: only the first 5 seconds")
        go = gr.Button("3. Swap", variant="primary")
        result = gr.Video(label="Result")
        note = gr.Markdown()
        go.click(run, [photo, video, who, sharpen, quick], [result, note])
    return demo


def main():
    global swapper
    p = argparse.ArgumentParser()
    p.add_argument("--share", action="store_true", help="make a public link")
    p.add_argument("--password", default="", help="ask for this password (user name: me)")
    p.add_argument("--port", type=int, default=7860)
    p.add_argument("--models", default=DEFAULT_MODEL_DIR)
    a = p.parse_args()

    swapper = FaceSwapper(a.models)
    build().queue(default_concurrency_limit=1).launch(
        share=a.share,
        server_port=a.port,
        auth=("me", a.password) if a.password else None,
    )


if __name__ == "__main__":
    main()
