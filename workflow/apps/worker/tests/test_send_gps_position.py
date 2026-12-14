import pytest
from worker.workflows.send_gps_position import (
    build_email,
    check_token,
    validate_position,
)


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
