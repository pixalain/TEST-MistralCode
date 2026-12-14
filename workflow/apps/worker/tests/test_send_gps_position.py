import pydantic
import pytest
from worker.workflows.send_gps_position import (
    WebhookRequest,
    build_email,
    check_token,
    parse_position_payload,
    validate_position,
)


def make_request(body: dict | None, raw_body: str | None = None) -> WebhookRequest:
    return WebhookRequest(
        method="POST",
        path="/",
        headers={},
        query_params={},
        body=body,
        raw_body=raw_body,
    )


def test_parse_position_payload_from_body() -> None:
    req = make_request(
        {"token": "t", "latitude": 48.8566, "longitude": 2.3522, "accuracy": 10.0}
    )
    payload = parse_position_payload(req)
    assert payload.latitude == 48.8566
    assert payload.longitude == 2.3522
    assert payload.accuracy == 10.0


def test_parse_position_payload_from_raw_body() -> None:
    req = make_request(
        None, raw_body='{"token": "t", "latitude": 1.5, "longitude": 2.5}'
    )
    payload = parse_position_payload(req)
    assert payload.latitude == 1.5
    assert payload.token == "t"


def test_parse_position_payload_rejects_non_json_raw_body() -> None:
    with pytest.raises(ValueError):
        parse_position_payload(make_request(None, raw_body="not json"))


def test_parse_position_payload_rejects_non_object_body() -> None:
    with pytest.raises(TypeError):
        parse_position_payload(make_request([1, 2, 3]))
    with pytest.raises(TypeError):
        parse_position_payload(make_request(None))


def test_parse_position_payload_rejects_missing_fields() -> None:
    with pytest.raises(pydantic.ValidationError):
        parse_position_payload(make_request({"token": "t", "latitude": 1.0}))


def test_validate_position_accepts_valid_coordinates() -> None:
    validate_position(48.8566, 2.3522)
    validate_position(-90.0, -180.0)
    validate_position(90.0, 180.0)


@pytest.mark.parametrize(
    "lat,lon", [(91.0, 0.0), (-90.1, 0.0), (0.0, 180.1), (0.0, -181.0)]
)
def test_validate_position_rejects_out_of_range(lat: float, lon: float) -> None:
    with pytest.raises(ValueError):
        validate_position(lat, lon)


def test_check_token_accepts_matching_token() -> None:
    check_token("secret", "secret")


def test_check_token_rejects_wrong_or_missing_expected() -> None:
    with pytest.raises(PermissionError):
        check_token("secret", "other")
    with pytest.raises(PermissionError):
        check_token("secret", None)
    with pytest.raises(PermissionError):
        check_token("secret", "")


def test_build_email_contains_map_image_links_and_coordinates() -> None:
    email = build_email(
        "me@example.com", 48.8566, 2.3522, 12.0, "2026-06-09T10:00:00+00:00"
    )
    assert email.to == "me@example.com"
    assert "48.856600" in email.html_body
    assert "2.352200" in email.html_body
    assert "staticmap.openstreetmap.de" in email.html_body
    assert "openstreetmap.org" in email.html_body
    assert "google.com/maps" in email.html_body
    assert "±12 m" in email.html_body
    assert "48.856600" in email.body
    assert "2026-06-09T10:00:00+00:00" in email.subject


def test_build_email_escapes_html() -> None:
    email = build_email("me@example.com", 0.0, 0.0, None, "t<script>")
    assert "<script>" not in email.html_body
    assert "t&lt;script&gt;" in email.html_body
