"""The "Linked accounts" button of reports and appeals."""

from __future__ import annotations

import logging

from xcore_protocol.generated.moderation import ModerationAltsResponseV1

from ... import alts_view
from ...access import Permission
from ...bus.transport import RpcFailed
from ...handlers_alts import failure_text
from ...i18n import t
from ...retry import TRANSIENT_EXCEPTIONS
from ...rpc.mindustry_rpc import NoLiveServerError
from ..cards import case_secrets
from ..model import Case

logger = logging.getLogger(__name__)


def has_subject(case: Case) -> bool:
    return bool(case.subject and case.subject.player_uuid)


async def alts(context) -> str:
    """Looks the subject up in the game servers' ledger; the plugin logs the lookup with
    the case number, so the reason anyone looked is on record."""
    case = context.case
    if not context.service.settings.access.allows(
        context.member, Permission.MODERATION_ALTS
    ):
        return t(context.locale, "alts-no-permission")
    if not has_subject(case):
        return t(context.locale, "alts-not-found")
    try:
        payload = await context.service.transport.rpc_alts(
            target=case.subject.player_uuid,
            actor_name=context.member.display_name,
            actor_discord_id=str(context.member.id),
            case_number=case.number,
            timeout_ms=context.service.settings.rpc_timeout_ms,
        )
    except (NoLiveServerError, RpcFailed, *TRANSIENT_EXCEPTIONS) as error:
        logger.warning("Alts lookup for case %s failed: %s", case.number, error)
        return failure_text(context.locale, error)
    if payload is None:
        return t(context.locale, "alts-disabled")
    response = ModerationAltsResponseV1.from_payload(payload)
    return alts_view.render(response, context.locale, secrets=case_secrets(case))
