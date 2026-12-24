package org.xcore.plugin.service.moderation.warn;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.WarnsConfig;
import org.xcore.plugin.service.TimeService;
import org.xcore.plugin.service.moderation.warn.WarnLadder.Punishment;
import org.xcore.plugin.service.moderation.warn.WarnLadder.Step;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class WarnLadderTest {

    /** A ladder of {@code warns, action, duration} triples. */
    static WarnLadder ladder(String... steps) {
        var secrets = new TomlSecretsConfig();
        for (int i = 0; i < steps.length; i += 3) {
            var step = new WarnsConfig.Step();
            step.warns = Integer.parseInt(steps[i]);
            step.action = steps[i + 1];
            step.duration = steps[i + 2];
            secrets.moderation.warns.steps.add(step);
        }
        return new WarnLadder(secrets, new TimeService());
    }

    @Test
    void withoutStepsNoNumberOfWarnsPunishes() {
        assertThat(ladder().stepFor(100)).isEmpty();
    }

    @Test
    void theHighestReachedStepAppliesAndRepeatsUntilTheNextOne() {
        // Written out of order on purpose.
        var ladder = ladder("5", "ban", "7d", "3", "mute", "1d");

        assertThat(ladder.stepFor(2)).isEmpty();
        assertThat(ladder.stepFor(3)).contains(new Step(3, Punishment.MUTE, Duration.ofDays(1)));
        assertThat(ladder.stepFor(4)).contains(new Step(3, Punishment.MUTE, Duration.ofDays(1)));
        assertThat(ladder.stepFor(5)).contains(new Step(5, Punishment.BAN, Duration.ofDays(7)));
        assertThat(ladder.stepFor(9)).contains(new Step(5, Punishment.BAN, Duration.ofDays(7)));
    }

    @Test
    void onlyABanCanBePermanent() {
        assertThat(ladder("3", "ban", "permanent").stepFor(3)).contains(new Step(3, Punishment.BAN, null));
        assertThat(ladder("3", "mute", "permanent").stepFor(3)).isEmpty();
    }

    @Test
    void aStepThatCannotBeReadIsSkippedAndTheRestStay() {
        var ladder = ladder("0", "mute", "1d", "1", "kick", "1d", "1", "mute", "", "1", "mute", "0", "1", "mute", "soon",
                "3", "mute", "12h");

        assertThat(ladder.stepFor(2)).isEmpty();
        assertThat(ladder.stepFor(3)).contains(new Step(3, Punishment.MUTE, Duration.ofHours(12)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1mo", "1.5d", "1d 12h", "7days", "-1d", "99999999999d", "999999y", "3651d"})
    void aDurationThatIsNotWhollyUnderstoodOrIsTooLongIsSkipped(String duration) {
        assertThat(ladder("1", "ban", duration).stepFor(1)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1d12h", "36H", " 36h "})
    void aDurationCanCombineUnits(String duration) {
        assertThat(ladder("1", "ban", duration).stepFor(1)).contains(new Step(1, Punishment.BAN, Duration.ofHours(36)));
    }
}
