"""Ranking: the golden queries against the built database, through the reference
implementation of the runtime ranking (build_dict.rank.search)."""

import pytest

from build_dict.rank import ident, search

from conftest import load_shared

GOLDEN = load_shared("golden_queries.json")


def test_golden_file_is_big_enough():
    assert len(GOLDEN) >= 60
    assert len({c["q"] for c in GOLDEN}) == len(GOLDEN)


@pytest.mark.parametrize("case", GOLDEN, ids=lambda c: repr(c["q"]))
def test_golden_query(con, case):
    got = [ident(con, r[3]) for r in search(con, case["q"])]
    assert got[: len(case["top"])] == case["top"], f"top of {case['q']!r}: {got[:6]}"
    for want in case["contains"]:
        assert want in got[:10], f"{want} not in first 10 for {case['q']!r}: {got[:10]}"


def test_results_are_capped_and_unique(con):
    for q in ("a", "s", "ge", "ver", "un", "the", "sch"):
        rows = search(con, q)
        assert 0 < len(rows) <= 50
        assert len({r[3] for r in rows}) == len(rows)


def test_empty_query(con):
    assert search(con, "") == [] and search(con, " -?! ") == []


def test_prefix_results_follow_weight(con):
    """After the exact tier, prefix hits come in weight order: common lemmas, then forms of
    common words, then rare entries and phrases."""
    for q in ("hau", "geh", "wass", "sch", "be"):
        weights = [r[2] for r in search(con, q) if r[1] != q]
        assert weights == sorted(weights), q
        assert weights[0] < 10_000_000, "a common lemma leads"
