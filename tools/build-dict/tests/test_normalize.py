"""The normaliser against the shared vectors (the Kotlin twin runs the same file)."""

import re

import pytest

from build_dict.normalize import ARTICLES, keys_for, normalize, tokens, umlaut_variant

from conftest import load_shared

VECTORS = load_shared("normalize_vectors.json")


def test_vector_file_is_big_enough():
    assert len(VECTORS["normalize"]) >= 80
    assert len(VECTORS["umlaut_variant"]) >= 20


@pytest.mark.parametrize("case", VECTORS["normalize"], ids=lambda c: repr(c["in"]))
def test_normalize(case):
    assert normalize(case["in"]) == case["out"]


@pytest.mark.parametrize("case", VECTORS["umlaut_variant"], ids=lambda c: repr(c["in"]))
def test_umlaut_variant(case):
    assert umlaut_variant(case["in"]) == case["out"]


@pytest.mark.parametrize("case", VECTORS["normalize"], ids=lambda c: repr(c["in"]))
def test_output_alphabet_and_idempotence(case):
    out = normalize(case["in"])
    assert re.fullmatch(r"[a-z0-9]*", out)
    # a key is a single token, so normalising it again changes nothing
    assert normalize(out) == out


def test_single_article_is_kept():
    for a in ARTICLES:
        assert normalize(a) == a
        assert tokens(a + " x") == [a, "x"]
        assert normalize(a + " x") == "x"


def test_keys_for():
    assert keys_for("Müller") == ["muller", "mueller"]
    assert keys_for("Haus") == ["haus"]
    assert keys_for("…") == []
