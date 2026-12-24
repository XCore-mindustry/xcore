package org.xcore.plugin.service.moderation;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditActorType;
import org.xcore.plugin.model.AuditAppendCommand;
import org.xcore.plugin.model.AuditAppendResult;
import org.xcore.plugin.model.AuditOriginChannel;
import org.xcore.plugin.service.NetworkService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The actors {@link ModerationServiceAvajeTest} does not reach: those who act through the bot. */
class ModerationAuditTest {
    private final AuditService auditService = mock(AuditService.class);
    private final NetworkService network = mock(NetworkService.class);
    private final ModerationAudit audit = new ModerationAudit(auditService, network, new TomlXcoreConfig());

    @Test
    void somebodyOnDiscordIsRecordedByTheirDiscordAccount() {
        var command = appendedBy(ModerationActor.onDiscord("Alice", "42"));

        assertThat(command.actor().type).isEqualTo(AuditActorType.DISCORD_USER);
        assertThat(command.actor().id).isEqualTo("42");
        assertThat(command.actor().discordId).isEqualTo("42");
        assertThat(command.origin().channel).isEqualTo(AuditOriginChannel.DISCORD);
    }

    @Test
    void aDiscordNameCannotPassForTheConsole() {
        for (var name : new String[]{"console", "remote-console@hub"}) {
            assertThat(appendedBy(ModerationActor.onDiscord(name, "42")).actor().type).isEqualTo(AuditActorType.DISCORD_USER);
        }
    }

    @Test
    void anEntryThatWasNotWrittenIsNotPublished() {
        when(auditService.append(any())).thenThrow(new IllegalStateException("mongo down"));

        audit.post(append(ModerationActor.CONSOLE));

        verifyNoInteractions(network);
    }

    private AuditAppendCommand appendedBy(ModerationActor actor) {
        org.mockito.Mockito.reset(auditService);
        when(auditService.append(any())).thenReturn(AuditAppendResult.failure("not needed here"));
        append(actor);
        var command = ArgumentCaptor.forClass(AuditAppendCommand.class);
        verify(auditService).append(command.capture());
        return command.getValue();
    }

    private org.xcore.plugin.model.AuditRecord append(ModerationActor actor) {
        return audit.append(AuditAction.WARN, ModerationAudit.target("player", 7, "Player", null), actor, "spam",
                ModerationAudit.details(null, null));
    }
}
