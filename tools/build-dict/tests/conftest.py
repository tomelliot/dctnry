import json
import sqlite3

import pytest

from build_dict.rank import open_db
from build_dict.sources import ASSET_DB, OUT, SHARED


@pytest.fixture(scope="session")
def con() -> sqlite3.Connection:
    if not ASSET_DB.exists() and not (OUT / "dict.db").exists():
        pytest.skip("dictionary not built; run `uv run build-dict all`")
    return open_db()


def load_shared(name: str):
    return json.loads((SHARED / name).read_text(encoding="utf-8"))
