from __future__ import annotations

from pathlib import Path

import pytest
from xcore_protocol import generated
from xcore_protocol.paths import fixtures_root, spec_root
from xcore_protocol.schema_validation import assert_invalid, assert_valid, load_json

MODELS = {
    "moderation.warn.created": generated.ModerationWarnCreatedV1,
    "moderation.warn.request": generated.ModerationWarnRequestV1,
    "moderation.warn.response": generated.ModerationWarnResponseV1,
    "moderation.warn.revoke.request": generated.ModerationWarnRevokeRequestV1,
    "moderation.warn.revoke.response": generated.ModerationWarnRevokeResponseV1,
}


def _fixtures(kind: str) -> list[Path]:
    return sorted((fixtures_root() / kind / "moderation").glob("moderation.warn.*.json"))


def _message_type(fixture: Path) -> str:
    return fixture.name.partition(".v1")[0]


def _schema(fixture: Path) -> Path:
    return spec_root() / "messages" / "moderation" / f"{_message_type(fixture)}.v1.json"


def test_every_warn_message_has_valid_and_invalid_fixtures() -> None:
    assert {_message_type(path) for path in _fixtures("valid")} == set(MODELS)
    assert {_message_type(path) for path in _fixtures("invalid")} == set(MODELS)


@pytest.mark.parametrize("fixture", _fixtures("valid"), ids=lambda path: path.name)
def test_valid_fixture_roundtrips_through_the_generated_model(fixture: Path) -> None:
    assert_valid(_schema(fixture), fixture)
    payload = load_json(fixture)
    assert MODELS[_message_type(fixture)].from_payload(payload).to_payload() == payload


@pytest.mark.parametrize("fixture", _fixtures("invalid"), ids=lambda path: path.name)
def test_invalid_fixture_is_refused_by_the_schema_and_the_model(fixture: Path) -> None:
    assert_invalid(_schema(fixture), fixture)
    with pytest.raises((KeyError, TypeError, ValueError)):
        MODELS[_message_type(fixture)].from_payload(load_json(fixture))
