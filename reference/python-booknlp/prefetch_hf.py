"""Populate $HF_HOME with the Hugging Face base models BookNLP's small model needs.

It makes exactly the from_pretrained calls BookNLP 1.0.7 makes (tagger.py:58-59,
speaker_attribution.py:42-44, bert_coref_quote_pronouns.py:56-57), with the default
revision "main", so the cache afterwards holds what an offline run will look up,
including the ".no_exist" markers for optional files.

Called by setup.sh only when downloads are allowed. Usage:
    python -I prefetch_hf.py google/bert_uncased_L-4_H-256_A-4 [...]
"""

import sys

from transformers import BertModel, BertTokenizer


def main(names):
    for name in names:
        BertTokenizer.from_pretrained(name, do_lower_case=False, do_basic_tokenize=False)
        BertModel.from_pretrained(name)
        print("fetched %s" % name)


if __name__ == "__main__":
    main(sys.argv[1:])
