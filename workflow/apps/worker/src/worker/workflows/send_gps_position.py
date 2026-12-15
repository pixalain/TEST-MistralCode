import hmac
import json
import os
from datetime import UTC, datetime
from html import escape

import pydantic
from mistralai import workflows
from mistralai.workflows import Depends
from mistralai.workflows.plugins.mistralai.connectors import (
    ToolCallClient,
    connector,
    uses_connectors,
)

gmail_connector = connector("gmail", run_as="deployment")

STATIC_MAP_URL = (
    "https://staticmap.openstreetmap.de/staticmap.php"
    "?center={lat},{lon}&zoom=16&size=600x300&maptype=mapnik&markers={lat},{lon},red-pushpin"
)
OSM_LINK = "https://www.openstreetmap.org/?mlat={lat}&mlon={lon}#map=17/{lat}/{lon}"
GOOGLE_MAPS_LINK = "https://www.google.com/maps?q={lat},{lon}"


class WebhookRequest(pydantic.BaseModel):
    """Raw HTTP request delivered to a webhook-triggered workflow."""

    method: str
    path: str | None = None
    headers: dict[str, str] = pydantic.Field(default_factory=dict)
    query_params: dict[str, str] = pydantic.Field(default_factory=dict)
    body: dict | list | str | None = None
    raw_body: str | None = None


class GpsPayload(pydantic.BaseModel):
    token: str
    latitude: float
    longitude: float
    accuracy: float | None = None
    timestamp: str | None = None


class EmailContent(pydantic.BaseModel):
    to: str
    subject: str
    body: str
    html_body: str


class GpsMailOutput(pydantic.BaseModel):
    sent: bool
    to: str
    message_id: str | None = None


def parse_position_payload(request: WebhookRequest) -> GpsPayload:
    data = request.body
    if data is None and request.raw_body:
        try:
            data = json.loads(request.raw_body)
        except ValueError:
            raise ValueError("raw_body n'est pas du JSON valide") from None
    if not isinstance(data, dict):
        raise TypeError("le corps de la requête doit être un objet JSON")
    return GpsPayload.model_validate(data)


def validate_position(latitude: float, longitude: float) -> None:
    if not -90.0 <= latitude <= 90.0:
        raise ValueError(f"latitude hors limites: {latitude}")
    if not -180.0 <= longitude <= 180.0:
        raise ValueError(f"longitude hors limites: {longitude}")


def check_token(provided: str, expected: str | None) -> None:
    if not expected or not hmac.compare_digest(provided, expected):
        raise PermissionError("invalid token")


def build_email(
    to: str, latitude: float, longitude: float, accuracy: float | None, timestamp: str
) -> EmailContent:
    validate_position(latitude, longitude)
    lat_s = f"{latitude:.6f}"
    lon_s = f"{longitude:.6f}"
    map_img = STATIC_MAP_URL.format(lat=lat_s, lon=lon_s)
    osm_link = OSM_LINK.format(lat=lat_s, lon=lon_s)
    gmaps_link = GOOGLE_MAPS_LINK.format(lat=lat_s, lon=lon_s)
    accuracy_s = f"±{accuracy:.0f} m" if accuracy is not None else "inconnue"
    subject = f"SosByPhone — position GPS du {timestamp}"
    body = (
        "Position envoyée depuis SosByPhone :\n\n"
        f"Latitude  : {lat_s}\n"
        f"Longitude : {lon_s}\n"
        f"Précision : {accuracy_s}\n"
        f"Horodatage : {timestamp}\n\n"
        f"Carte (OpenStreetMap) : {osm_link}\n"
        f"Carte (Google Maps)  : {gmaps_link}\n"
    )
    html_body = f"""<html><body>
<h2>📍 Position envoyée depuis SosByPhone</h2>
<p><a href="{escape(map_img)}"><img src="{escape(map_img)}" alt="Carte de la position" width="600" height="300" style="border:1px solid #ccc"/></a></p>
<table cellpadding="6">
<tr><td><b>Latitude</b></td><td>{escape(lat_s)}</td></tr>
<tr><td><b>Longitude</b></td><td>{escape(lon_s)}</td></tr>
<tr><td><b>Précision</b></td><td>{escape(accuracy_s)}</td></tr>
<tr><td><b>Horodatage</b></td><td>{escape(timestamp)}</td></tr>
</table>
<p>
<a href="{escape(osm_link)}">Voir sur OpenStreetMap</a> ·
<a href="{escape(gmaps_link)}">Voir sur Google Maps</a>
</p>
</body></html>"""
    return EmailContent(to=to, subject=subject, body=body, html_body=html_body)


@workflows.activity(name="build-gps-email", retry_policy_max_attempts=1)
async def build_gps_email(request: WebhookRequest) -> EmailContent:
    payload = parse_position_payload(request)
    check_token(payload.token, os.environ.get("GPS_MAIL_TOKEN"))
    recipient = os.environ.get("GPS_MAIL_RECIPIENT")
    if not recipient:
        raise ValueError("GPS_MAIL_RECIPIENT non configuré")
    timestamp = payload.timestamp or datetime.now(UTC).isoformat()
    return build_email(
        recipient, payload.latitude, payload.longitude, payload.accuracy, timestamp
    )


@workflows.activity(name="send-gps-email")
async def send_gps_email(
    email: EmailContent,
    gmail: ToolCallClient = Depends(gmail_connector),  # noqa: B008
) -> str | None:
    result = await gmail.call_tool(
        tool_name="send_email",
        arguments={
            "to": [email.to],
            "subject": email.subject,
            "body": email.body,
            "htmlBody": email.html_body,
        },
    )
    message_id = None
    content = result.get("content") if isinstance(result, dict) else None
    if isinstance(content, list) and content and isinstance(content[0], dict):
        try:
            parsed = json.loads(content[0].get("text", "{}"))
            message_id = parsed.get("id")
        except (ValueError, AttributeError):
            message_id = None
    return message_id


@workflows.workflow.define(name="send-gps-position")
@uses_connectors(gmail_connector)
class SendGpsPositionWorkflow:
    @workflows.workflow.entrypoint
    async def run(self, request: WebhookRequest) -> GpsMailOutput:
        email = await build_gps_email(request)
        message_id = await send_gps_email(email)
        return GpsMailOutput(sent=True, to=email.to, message_id=message_id)
