package org.xcore.protocol.packet.mod;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModFeaturesTest {
    @Test
    void encodesInAStableOrderAndReadsItBack() {
        String text = ModFeatures.encode(List.of(ModFeatures.TOLERANT_READERS, ModFeatures.BAN_ROLLBACK));
        assertEquals("ban-rollback,tolerant-readers", text);
        assertEquals(Set.of(ModFeatures.BAN_ROLLBACK, ModFeatures.TOLERANT_READERS), ModFeatures.decode(text));
    }

    @Test
    void keepsUnknownFeaturesForNewerPeersAndDropsMalformedOnes() {
        assertEquals(Set.of("history.v3", "ban-rollback"),
                ModFeatures.decode(" history.v3 ,,Bad,ban-rollback,-x, with space"));
    }

    @Test
    void anOldPeerOrADamagedPacketAnnouncesNothing() {
        assertEquals(Set.of(), ModFeatures.decode(null));
        assertEquals(Set.of(), ModFeatures.decode(""));
        assertEquals(Set.of(), ModFeatures.decode("a,".repeat(ModFeatures.MAX_LENGTH)));
    }
}
