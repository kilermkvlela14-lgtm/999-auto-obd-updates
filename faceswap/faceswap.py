"""Video face swap: put the face from one photo onto the people in a video.

Steps for every frame of the video:
  1. find the faces (InsightFace detector)
  2. swap each one for the face in your photo (inswapper model)
  3. optionally sharpen the swapped face (GFPGAN model)
Then ffmpeg joins the frames back into a video with the original sound.

Command line use:
  python faceswap.py --face me.jpg --video clip.mp4 --out result.mp4
"""

import argparse
import hashlib
import os
import shutil
import subprocess
import urllib.request
import zipfile

import cv2
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_MODEL_DIR = os.path.join(HERE, "models")

# file name -> (download link, SHA-256 checksum)
MODELS = {
    "buffalo_l.zip": (
        "https://github.com/deepinsight/insightface/releases/download/v0.7/buffalo_l.zip",
        "80ffe37d8a5940d59a7384c201a2a38d4741f2f3c51eef46ebb28218a7b0ca2f",
    ),
    "inswapper_128.onnx": (
        "https://github.com/facefusion/facefusion-assets/releases/download/models-3.0.0/inswapper_128.onnx",
        "a290273ed497312095dac48cdef20feec9d5208298223dd01288ab202b54bea7",
    ),
    "gfpgan_1.4.onnx": (
        "https://github.com/facefusion/facefusion-assets/releases/download/models-3.0.0/gfpgan_1.4.onnx",
        "accc4757b26bdb89b32b4d3500d4f79c9dff97c1dd7c7104bf9dcb95e3311385",
    ),
}

# Where the eyes, nose and mouth corners sit in a 512x512 face for GFPGAN.
FFHQ_512 = np.array(
    [
        [0.37691676, 0.46864664],
        [0.62285697, 0.46912813],
        [0.50123859, 0.61331904],
        [0.39308822, 0.72541100],
        [0.61150205, 0.72490465],
    ],
    dtype=np.float32,
) * 512


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def download_models(model_dir=DEFAULT_MODEL_DIR):
    """Download the AI models once and check they are not corrupted."""
    os.makedirs(model_dir, exist_ok=True)
    for name, (url, checksum) in MODELS.items():
        path = os.path.join(model_dir, name)
        if os.path.exists(path) and _sha256(path) == checksum:
            continue
        print(f"Downloading {name} ...", flush=True)
        tmp = path + ".part"
        urllib.request.urlretrieve(url, tmp)
        if _sha256(tmp) != checksum:
            os.remove(tmp)
            raise RuntimeError(f"{name} downloaded wrong (checksum mismatch). Try again.")
        os.replace(tmp, path)
    buffalo_dir = os.path.join(model_dir, "buffalo_l")
    if not os.path.exists(os.path.join(buffalo_dir, "det_10g.onnx")):
        with zipfile.ZipFile(os.path.join(model_dir, "buffalo_l.zip")) as zf:
            zf.extractall(buffalo_dir)
    return model_dir


def _providers():
    import onnxruntime as ort

    available = ort.get_available_providers()
    wanted = ["CUDAExecutionProvider", "CPUExecutionProvider"]
    return [p for p in wanted if p in available]


class FaceSwapper:
    def __init__(self, model_dir=DEFAULT_MODEL_DIR):
        import onnxruntime as ort
        from insightface import model_zoo
        from insightface.app import FaceAnalysis

        download_models(model_dir)
        providers = _providers()
        self.on_gpu = providers[0] == "CUDAExecutionProvider"
        print("Running on", "GPU" if self.on_gpu else "CPU (slow)", flush=True)

        self.analyser = FaceAnalysis(
            name=os.path.join(model_dir, "buffalo_l"),
            allowed_modules=["detection", "recognition"],
            providers=providers,
        )
        self.analyser.prepare(ctx_id=0, det_size=(640, 640))
        self.swapper = model_zoo.get_model(
            os.path.join(model_dir, "inswapper_128.onnx"), providers=providers
        )
        self.enhancer = ort.InferenceSession(
            os.path.join(model_dir, "gfpgan_1.4.onnx"), providers=providers
        )

    # ---------- faces ----------

    def faces(self, img):
        return self.analyser.get(img)

    @staticmethod
    def _area(face):
        x1, y1, x2, y2 = face.bbox
        return (x2 - x1) * (y2 - y1)

    def source_face(self, img):
        found = self.faces(img)
        if not found:
            # close-up selfies: the detector misses faces that fill the whole picture,
            # so add a border around the photo and look again
            h, w = img.shape[:2]
            pad = max(h, w) // 2
            img = cv2.copyMakeBorder(img, pad, pad, pad, pad, cv2.BORDER_CONSTANT, value=(0, 0, 0))
            found = self.faces(img)
        if not found:
            raise ValueError("No face found in your photo. Use a clear, front-facing photo.")
        return max(found, key=self._area)

    # ---------- sharpening ----------

    def enhance(self, frame, kps, strength=0.8):
        """Sharpen one face with GFPGAN and blend it back into the frame."""
        matrix, _ = cv2.estimateAffinePartial2D(kps.astype(np.float32), FFHQ_512, method=cv2.LMEDS)
        if matrix is None:
            return frame
        crop = cv2.warpAffine(frame, matrix, (512, 512), borderMode=cv2.BORDER_REPLICATE)

        x = crop[:, :, ::-1].astype(np.float32) / 255.0
        x = (x - 0.5) / 0.5
        x = np.expand_dims(x.transpose(2, 0, 1), 0)
        y = self.enhancer.run(None, {self.enhancer.get_inputs()[0].name: x})[0][0]
        y = (np.clip(y, -1, 1) + 1) / 2
        restored = (y.transpose(1, 2, 0)[:, :, ::-1] * 255).round().astype(np.uint8)

        # soft-edged mask so the sharpened face has no visible border
        mask = np.zeros((512, 512), dtype=np.float32)
        cv2.rectangle(mask, (40, 40), (472, 472), 1.0, -1)
        mask = cv2.GaussianBlur(mask, (0, 0), 20) * strength

        h, w = frame.shape[:2]
        inverse = cv2.invertAffineTransform(matrix)
        restored_full = cv2.warpAffine(restored, inverse, (w, h), borderMode=cv2.BORDER_REPLICATE)
        mask_full = cv2.warpAffine(mask, inverse, (w, h))[:, :, None]
        out = restored_full.astype(np.float32) * mask_full + frame.astype(np.float32) * (1 - mask_full)
        return out.round().astype(np.uint8)

    # ---------- one frame ----------

    def swap_frame(self, frame, source, only_biggest=False, sharpen=True):
        targets = self.faces(frame)
        if only_biggest and targets:
            targets = [max(targets, key=self._area)]
        for face in targets:
            frame = self.swapper.get(frame, face, source, paste_back=True)
            if sharpen:
                frame = self.enhance(frame, face.kps)
        return frame, len(targets)

    # ---------- whole video ----------

    def swap_video(
        self,
        face_photo,
        video_in,
        video_out,
        only_biggest=False,
        sharpen=True,
        max_seconds=None,
        label=True,
        progress=None,
    ):
        photo = cv2.imread(face_photo)
        if photo is None:
            raise ValueError("Could not open the face photo.")
        source = self.source_face(photo)

        cap = cv2.VideoCapture(video_in)
        if not cap.isOpened():
            raise ValueError("Could not open the video.")
        fps = cap.get(cv2.CAP_PROP_FPS) or 30.0
        total = int(cap.get(cv2.CAP_PROP_FRAME_COUNT)) or 0
        if max_seconds:
            limit = int(round(fps * max_seconds))
            total = min(total, limit) if total else limit

        ok, frame = cap.read()
        if not ok:
            raise ValueError("The video has no frames.")
        h, w = frame.shape[:2]  # read from the frame itself: phone videos are often rotated

        ffmpeg = shutil.which("ffmpeg")
        if not ffmpeg:
            raise RuntimeError("ffmpeg is not installed.")
        cmd = [ffmpeg, "-y", "-loglevel", "error",
               "-f", "rawvideo", "-pix_fmt", "bgr24", "-s", f"{w}x{h}", "-r", f"{fps}", "-i", "-"]
        if max_seconds:
            cmd += ["-t", f"{max_seconds}"]
        cmd += ["-i", video_in,
                "-map", "0:v:0", "-map", "1:a:0?",
                "-vf", "pad=ceil(iw/2)*2:ceil(ih/2)*2",
                "-c:v", "libx264", "-preset", "medium", "-crf", "18", "-pix_fmt", "yuv420p",
                "-c:a", "aac", "-shortest", "-movflags", "+faststart", video_out]
        encoder = subprocess.Popen(cmd, stdin=subprocess.PIPE)

        done = 0
        frames_with_faces = 0
        try:
            while ok:
                frame, count = self.swap_frame(frame, source, only_biggest, sharpen)
                if count:
                    frames_with_faces += 1
                if label:
                    _draw_label(frame)
                encoder.stdin.write(frame.tobytes())
                done += 1
                if progress:
                    progress(done, total)
                if max_seconds and done >= total:
                    break
                ok, frame = cap.read()
        finally:
            cap.release()
            encoder.stdin.close()
            encoder.wait()
        if encoder.returncode != 0:
            raise RuntimeError("ffmpeg failed to write the video.")
        return {"frames": done, "frames_with_faces": frames_with_faces}


def _draw_label(frame, text="AI-generated"):
    h, w = frame.shape[:2]
    scale = max(0.4, h / 1080 * 0.8)
    thick = max(1, int(round(scale * 2)))
    (tw, th), _ = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, scale, thick)
    pos = (w - tw - int(10 * scale) - 4, h - int(12 * scale) - 4)
    cv2.putText(frame, text, pos, cv2.FONT_HERSHEY_SIMPLEX, scale, (0, 0, 0), thick + 2, cv2.LINE_AA)
    cv2.putText(frame, text, pos, cv2.FONT_HERSHEY_SIMPLEX, scale, (255, 255, 255), thick, cv2.LINE_AA)


def main():
    p = argparse.ArgumentParser(description="Swap the face from a photo into a video.")
    p.add_argument("--face", required=True, help="photo of the face to put in")
    p.add_argument("--video", required=True, help="video to change")
    p.add_argument("--out", default="result.mp4", help="where to save the result")
    p.add_argument("--biggest-only", action="store_true", help="only swap the biggest face in each frame")
    p.add_argument("--no-sharpen", action="store_true", help="skip face sharpening (faster)")
    p.add_argument("--seconds", type=float, help="only do the first N seconds (quick test)")
    p.add_argument("--models", default=DEFAULT_MODEL_DIR, help="folder for the AI models")
    a = p.parse_args()

    swapper = FaceSwapper(a.models)

    def show(done, total):
        if done % 25 == 0 or done == total:
            print(f"  frame {done}/{total or '?'}", flush=True)

    info = swapper.swap_video(a.face, a.video, a.out, a.biggest_only, not a.no_sharpen, a.seconds, progress=show)
    print(f"Done: {a.out} ({info['frames']} frames, faces found in {info['frames_with_faces']})")


if __name__ == "__main__":
    main()
