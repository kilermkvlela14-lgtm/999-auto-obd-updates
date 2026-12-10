"""Builds FaceSwap_Colab.ipynb from faceswap.py and app.py (run after changing either)."""
import json, os

here = os.path.dirname(os.path.abspath(__file__))
read = lambda n: open(os.path.join(here, n), encoding="utf-8").read()

def md(text):
    return {"cell_type": "markdown", "metadata": {}, "source": text.splitlines(True)}

def code(text, title=None):
    meta = {"cellView": "form"} if title else {}
    return {"cell_type": "code", "metadata": meta, "execution_count": None, "outputs": [],
            "source": text.splitlines(True)}

cells = [
    md("# Face Swap (video)\n"
       "1. **Runtime > Change runtime type > T4 GPU** (needs a GPU).\n"
       "2. **Runtime > Run all**.\n"
       "3. Wait for a link that ends in **.gradio.live** at the bottom, open it (works on your phone too).\n"
       "4. Upload your photo and a video, press **Swap**.\n\n"
       "The first run downloads about 1.2 GB of AI models (a few minutes). "
       "Leave the *Quick test* box on until you like the result, then turn it off for the full video.\n\n"
       "For personal use only. Every result gets a small *AI-generated* label."),
    code("#@title 1. Install\n"
         "!nvidia-smi -L || echo 'NO GPU: Runtime > Change runtime type > T4 GPU'\n"
         "!pip install -q insightface==2.1 gradio\n"
         "!pip uninstall -y -q onnxruntime\n"
         "!pip install -q onnxruntime-gpu\n", title=True),
    code("%%writefile faceswap.py\n" + read("faceswap.py")),
    code("%%writefile app.py\n" + read("app.py")),
    code("#@title 3. Start (password is optional; the user name is: me)\n"
         "PASSWORD = \"\"  #@param {type:\"string\"}\n"
         "!python app.py --share --password \"$PASSWORD\"\n", title=True),
]
nb = {"nbformat": 4, "nbformat_minor": 0, "cells": cells,
      "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"},
                   "kernelspec": {"name": "python3", "display_name": "Python 3"}}}
with open(os.path.join(here, "FaceSwap_Colab.ipynb"), "w", encoding="utf-8") as f:
    json.dump(nb, f, indent=1, ensure_ascii=False)
print("wrote FaceSwap_Colab.ipynb")
