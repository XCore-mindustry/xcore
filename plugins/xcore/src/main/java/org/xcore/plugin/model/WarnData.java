package org.xcore.plugin.model;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.bson.codecs.pojo.annotations.BsonProperty;

import java.time.Instant;

/** An active warn. A player can have many; {@code expireDate} is when it stops counting. */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class WarnData extends Punishment {
    /** The number shown as {@code W-<warnId>}. */
    @BsonProperty("warn_id")
    public Integer warnId;

    /** The bot's request that gave the warn, so a repeated request does not give a second one. */
    @BsonProperty("request_id")
    public String requestId;

    /** When the player was shown the warn; null until then. */
    @BsonProperty("seen_at")
    public Instant seenAt;
}
