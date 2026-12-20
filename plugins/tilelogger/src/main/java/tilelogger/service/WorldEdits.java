package tilelogger.service;

import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.core.NetServer;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock;
import mindustry.world.blocks.storage.CoreBlock;
import tilelogger.ConfigCodec;
import tilelogger.Rect;
import tilelogger.TileLogger;
import tilelogger.TileState;

import java.io.*;
import java.util.*;

/** Game-thread validation, mutation and transient failure recovery shared by fill and rollback. */
final class WorldEdits {
    private WorldEdits() {}

    private record PowerLink(Building building, Team team, boolean reciprocal) {}
    record Image(Tile tile, Block block, Team team, int rotation, ConfigCodec.Encoded config,
            byte version, byte[] state, List<PowerLink> powerLinks) {
        static ConfigCodec.Encoded check(Tile tile) {
            if (tile.build != null && (tile.build.rotation < 0 || tile.build.rotation > 3))
                throw new IllegalArgumentException("Cannot restore non-cardinal rotation");
            var config = ConfigCodec.encode(tile.build == null ? null : tile.build.config());
            if (!config.supported())
                throw new IllegalArgumentException("Cannot restore current configuration");
            return config;
        }
        static Image capture(Tile tile) {
            var config = check(tile);
            byte[] state = null;
            byte version = 0;
            var powerLinks = new ArrayList<PowerLink>();
            if (tile.build != null) {
                // A transient before-image, never a historical inventory to replay on success.
                var bytes = new ByteArrayOutputStream() {
                    private void checkSize(int length) {
                        if (length > 4 * 1024 * 1024 - count)
                            throw new IllegalArgumentException("Building before-image exceeds 4 MiB");
                    }
                    @Override public synchronized void write(int value) { checkSize(1); super.write(value); }
                    @Override public synchronized void write(byte[] data, int offset, int length) {
                        checkSize(length); super.write(data, offset, length);
                    }
                };
                version = tile.build.version();
                tile.build.writeAll(new Writes(new DataOutputStream(bytes)));
                state = bytes.toByteArray();
                if (tile.build.power != null)
                    for (int i = 0; i < tile.build.power.links.size; i++) {
                        Building other = Vars.world.build(tile.build.power.links.get(i));
                        if (other != null && other.power != null)
                            powerLinks.add(new PowerLink(other, other.team,
                                    other.power.links.contains(tile.pos())));
                    }
            }
            return new Image(
                    tile, tile.block(), tile.team(), tile.build == null ? 0 : tile.build.rotation, config,
                    version, state, powerLinks);
        }
        void restore() {
            set(tile, block, team, rotation,
                    ConfigCodec.decode(config.type(), config.type() >= 5 ? config.bytes() : config.scalar()));
            if (state != null) {
                tile.build.readAll(new Reads(new DataInputStream(new ByteArrayInputStream(state))), version);
                // Team changes/removal unlink neighbors too; reading our module cannot repair them.
                for (PowerLink link : powerLinks)
                    if (!link.building.isValid() || link.building.team != link.team
                            || link.building.power == null)
                        throw new IllegalStateException("Power neighbor changed during recovery");
                for (PowerLink link : powerLinks) {
                    if (link.reciprocal) link.building.power.links.addUnique(tile.pos());
                    else link.building.power.links.removeValue(tile.pos());
                }
                if (tile.build.power != null) tile.build.updatePowerGraph();
                for (PowerLink link : powerLinks) NetServer.syncBuilding(link.building);
                NetServer.syncBuilding(tile.build);
            }
        }
    }
    static void set(Tile tile, Block block, Team team, int rotation, Object config) {
        if (tile.build != null && tile.block() == block) {
            if (tile.team() != team) Call.setTeam(tile.build, team);
            for (int turns = 0; tile.build.rotation != rotation && turns < 4; turns++)
                Call.rotateBlock(null, tile.build, true);
            if (tile.build.rotation != rotation)
                throw new IllegalStateException("Building rotation did not apply");
        } else {
            Call.setTile(tile, block, team, rotation);
        }
        if (tile.build != null && !Objects.deepEquals(tile.build.config(), config))
            tile.build.configureAny(config);
    }
    enum Check { OK, PROTECTED, CONFLICT, UNRESTORABLE }
    static Set<Integer> footprint(Tile anchor, Block block, Rect area) {
        var positions = new HashSet<Integer>();
        for (int dx = 0; dx < block.size; dx++)
            for (int dy = 0; dy < block.size; dy++) {
                int x = anchor.x + block.sizeOffset + dx, y = anchor.y + block.sizeOffset + dy;
                if (!area.contains(x, y) || Vars.world.tile(x, y) == null)
                    throw new IllegalArgumentException("Building footprint out of selection");
                positions.add(arc.math.geom.Point2.pack(x, y));
            }
        return positions;
    }
    private static boolean matches(Tile tile, TileState expected) {
        if (expected == null || expected.destroy || expected.block == 0)
            return tile.block() == Blocks.air;
        return tile.build != null && tile.build.tile == tile
                && Short.toUnsignedInt(tile.blockID()) == expected.block && tile.team().id == expected.team
                && tile.build.rotation == expected.rotation
                && Objects.deepEquals(tile.build.config(), expected.getConfig());
    }
    static Check validate(TileState change, Rect area, Set<Integer> reserved) {
        Tile tile = change.tile();
        Block target = change.destroy ? Blocks.air : change.block();
        if (tile == null || target == null)
            return Check.UNRESTORABLE;
        if (!change.destroy && (change.rotation < 0 || change.rotation > 3))
            return Check.UNRESTORABLE;
        if (tile.block() instanceof CoreBlock || target instanceof CoreBlock)
            return Check.PROTECTED;
        if (tile.block() instanceof ConstructBlock || target instanceof ConstructBlock)
            return Check.CONFLICT;
        try {
            var current = TileLogger.currentState(change.x, change.y);
            if ((current == null ? 0 : current.sequence) != change.expectedSequence
                    || !matches(tile, current))
                return Check.CONFLICT;
            var covered = footprint(tile, tile.block(), area);
            covered.addAll(footprint(tile, target, area));
            for (int position : covered) {
                Tile other = Vars.world.tile(position);
                if (other.block() instanceof CoreBlock)
                    return Check.PROTECTED;
                if (other.build != null && other.build != tile.build)
                    return Check.CONFLICT;
                if (reserved.contains(position))
                    return Check.CONFLICT;
            }
            if (!change.destroy)
                change.getConfig();
            Image.check(tile);
            reserved.addAll(covered);
            return Check.OK;
        } catch (IllegalArgumentException invalid) {
            return Check.UNRESTORABLE;
        }
    }
}
