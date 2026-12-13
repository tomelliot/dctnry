import pytest

from build_dict.merge import verify_determinism


@pytest.mark.slow
def test_same_inputs_same_bytes():
    """Rebuilds the database twice (about 4 minutes). Run with: uv run pytest -m slow"""
    assert verify_determinism()
