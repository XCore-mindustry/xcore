package org.xcore.plugin.social.friends;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FriendshipMergeTest {

    private static final long NOW = 1_000_000L;

    @Test
    void aPairIsOrderedWhicheverWayItIsNamed() {
        assertThat(FriendPair.of("b", "a")).isEqualTo(FriendPair.of("a", "b"));
        assertThat(FriendPair.of("b", "a").id()).isEqualTo("a|b");
        assertThat(FriendPair.of("a", "b").other("a")).isEqualTo("b");
        assertThatThrownBy(() -> FriendPair.of("a", "a")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSourceFriendshipsMoveToTheTarget() {
        Friendship ann = accepted("src", "ann", "ann");
        Friendship bob = Friendship.request("src", "bob", 1, NOW + 10);
        Friendship each = accepted("src", "tgt", "src");
        Friendship lapsed = Friendship.request("eve", "src", 1, NOW - 1);

        var plan = FriendshipMerge.plan(List.of(ann, bob, each, lapsed), List.of(each), "src", "tgt", NOW);

        assertThat(plan.deletes()).containsExactlyInAnyOrder(ann.pair(), bob.pair(), each.pair(), lapsed.pair());
        assertThat(plan.writes()).extracting(f -> f.pair().id(), Friendship::requestedBy)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("ann|tgt", "ann"),
                        org.assertj.core.groups.Tuple.tuple("bob|tgt", "tgt"));
    }

    @Test
    void acceptedBeatsPendingAndTheTargetKeepsItsOwnOtherwise() {
        Friendship sourceCat = accepted("src", "cat", "cat");
        Friendship targetCat = Friendship.request("tgt", "cat", 1, NOW + 10);
        Friendship sourceDan = Friendship.request("dan", "src", 1, NOW + 10);
        Friendship targetDan = accepted("tgt", "dan", "dan");

        var plan = FriendshipMerge.plan(List.of(sourceCat, sourceDan), List.of(targetCat, targetDan), "src", "tgt", NOW);

        assertThat(plan.writes()).singleElement().satisfies(f -> {
            assertThat(f.pair()).isEqualTo(FriendPair.of("tgt", "cat"));
            assertThat(f.accepted()).isTrue();
        });
    }

    private static Friendship accepted(String one, String other, String requestedBy) {
        return new Friendship(FriendPair.of(one, other), Friendship.Status.ACCEPTED, requestedBy, 1, 2, 0);
    }
}
