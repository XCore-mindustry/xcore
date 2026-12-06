import logging
from unittest.mock import AsyncMock, MagicMock

from bot_fakes import make_bot, make_settings

from xcore_discord_bot.daemons.staff_sync_daemon import StaffSyncResult


async def test_constructor_and_close_use_the_injected_dependencies():
    bot = make_bot()
    assert bot.container.settings is bot.settings
    bot.store.connect.assert_not_called()
    bot.bus.connect.assert_not_called()

    await bot.close()

    bot.store.close.assert_awaited_once()
    bot.bus.close.assert_awaited_once()
    assert bot.is_closed()


async def test_setup_and_ready_start_the_staff_role_sync(caplog):
    caplog.set_level(logging.INFO)
    bot = make_bot()
    container = bot.container
    container.staff_sync_daemon = MagicMock()
    container.staff_sync_daemon.reconcile = AsyncMock(
        return_value=StaffSyncResult(1, 0)
    )
    container.staff_sync_daemon.stop = AsyncMock()
    container.punishments.ensure_indexes = AsyncMock()
    container.audit.ensure_indexes = AsyncMock()
    container.presence_daemon.start = MagicMock()
    container.rating_merge_daemon.start = MagicMock()
    container.stream_supervisor.start = MagicMock()
    bot._sync_application_commands = AsyncMock()
    bot.change_presence = AsyncMock()

    try:
        await bot.setup_hook()
        await bot.on_ready()

        bot.store.connect.assert_awaited_once()
        bot.bus.connect.assert_awaited_once()
        container.punishments.ensure_indexes.assert_awaited_once()
        container.audit.ensure_indexes.assert_awaited_once()
        bot.change_presence.assert_awaited_once()
        bot._sync_application_commands.assert_awaited_once()
        container.staff_sync_daemon.start.assert_called_once()
        container.staff_sync_daemon.reconcile.assert_awaited_once()
        assert "Startup staff role sync failed" not in caplog.text
    finally:
        await bot.close()
    container.staff_sync_daemon.stop.assert_awaited_once()


async def test_with_every_case_flow_off_the_website_is_told_applications_are_off():
    bot = make_bot()
    container = bot.container
    assert not bot.settings.cases_enabled
    settings = MagicMock()
    settings.update_one = AsyncMock()
    container.cases.store = MagicMock()
    container.cases.store.database = {"case_settings": settings}
    for name in ("punishments", "audit"):
        getattr(container, name).ensure_indexes = AsyncMock()
    for daemon in ("presence_daemon", "rating_merge_daemon", "stream_supervisor"):
        getattr(container, daemon).start = MagicMock()
    container.staff_sync_daemon = MagicMock()
    container.staff_sync_daemon.stop = AsyncMock()
    bot._sync_application_commands = AsyncMock()
    try:
        await bot.setup_hook()
    finally:
        await bot.close()
    settings.update_one.assert_awaited_once_with(
        {"_id": "applications"}, {"$set": {"enabled": False}}
    )


async def test_a_failed_case_storage_start_tells_the_website_applications_are_off():
    bot = make_bot(settings=make_settings(cases_reports_enabled=True))
    container = bot.container
    assert bot.settings.cases_enabled
    settings = MagicMock()
    settings.update_one = AsyncMock()
    container.cases.store = MagicMock()
    container.cases.store.load_locale_prefs = AsyncMock(
        side_effect=RuntimeError("down")
    )
    container.cases.store.database = {"case_settings": settings}
    container.cases_reconcile_daemon = MagicMock()
    container.cases_reconcile_daemon.stop = AsyncMock()
    for name in ("punishments", "audit"):
        getattr(container, name).ensure_indexes = AsyncMock()
    for daemon in ("presence_daemon", "rating_merge_daemon", "stream_supervisor"):
        getattr(container, daemon).start = MagicMock()
    container.staff_sync_daemon = MagicMock()
    container.staff_sync_daemon.stop = AsyncMock()
    bot._sync_application_commands = AsyncMock()
    try:
        await bot.setup_hook()
    finally:
        await bot.close()
    settings.update_one.assert_awaited_once_with(
        {"_id": "applications"}, {"$set": {"enabled": False}}
    )
