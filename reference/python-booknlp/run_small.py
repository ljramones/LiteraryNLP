"""Tiny driver: run Python BookNLP 1.0.7 (git 3d900fc) with the "small" model on one file.

    python -I -X utf8 run_small.py <model_path> <input.txt> <output_dir> <book_id>

Parameters are exactly those of the upstream example (examples/run_booknlp.py) except that
model is "small" and model_path points at the pre-placed, checksum-verified model files, so
BookNLP's own plain-HTTP download is skipped (english_booknlp.py:81-94 only downloads a model
file when it is absent). Output files: <output_dir>/<book_id>.{tokens,entities,quotes,
supersense,book,book.html}.
"""

import sys

from booknlp.booknlp import BookNLP


def main(argv):
    if len(argv) != 4:
        sys.exit(__doc__)
    model_path, input_file, output_dir, book_id = argv
    model_params = {
        "pipeline": "entity,quote,supersense,event,coref",
        "model": "small",
        "model_path": model_path,
    }
    booknlp = BookNLP("en", model_params)
    booknlp.process(input_file, output_dir, book_id)


if __name__ == "__main__":
    main(sys.argv[1:])
