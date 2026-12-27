"""Saves and loads trained models. Only files made here are loaded: each has its fingerprint in the file beside it."""

import hashlib
import json
from datetime import UTC, datetime
from pathlib import Path

import joblib
import sklearn

KEEP = 3


def _fingerprint(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def save(folder: Path, model: object, facts: dict) -> str:
    """The newest one is used. Going back: python -m ml.train --use VERSION."""
    folder.mkdir(parents=True, exist_ok=True)
    version = datetime.now(UTC).strftime("%Y%m%d-%H%M%S")
    path = folder / f"{version}.joblib"
    joblib.dump(model, path)
    facts = facts | {"version": version, "sha256": _fingerprint(path), "libraries": {"scikit-learn": sklearn.__version__, "joblib": joblib.__version__}}
    path.with_suffix(".json").write_text(json.dumps(facts, indent=2), encoding="utf-8")
    use(folder, version)
    for old in versions(folder)[:-KEEP]:
        (folder / f"{old}.joblib").unlink()
        (folder / f"{old}.json").unlink(missing_ok=True)
    return version


def versions(folder: Path) -> list[str]:
    return sorted(p.stem for p in folder.glob("*.joblib"))


def use(folder: Path, version: str) -> None:
    if version not in versions(folder):
        raise ValueError(f"There is no model {version}. There is: {', '.join(versions(folder)) or 'none'}")
    (folder / "current").write_text(version, encoding="utf-8")


def load(folder: Path) -> tuple[object, dict] | None:
    """None when there is no model, it is switched off, it was changed, or other library versions made it."""
    pointer = folder / "current"
    if not pointer.is_file():
        return None
    path = folder / f"{Path(pointer.read_text(encoding='utf-8').strip()).name}.joblib"
    facts_path = path.with_suffix(".json")
    if not path.is_file() or not facts_path.is_file():
        return None
    facts = json.loads(facts_path.read_text(encoding="utf-8"))
    if not facts.get("on") or facts.get("sha256") != _fingerprint(path) or facts["libraries"]["scikit-learn"] != sklearn.__version__:
        return None
    return joblib.load(path), facts
