# xcore-scene

Animated scenes in the world of a **vanilla** Mindustry v160 client: pictures, text, rings and lines that
move, react to the player and show live data. No client mod.

`example-plugin/` is a prototype hub built with it: a star system where every planet is a server.

## How it works

| | Carried by | When it crosses the network |
|---|---|---|
| Pictures | data assets of the map (`ImageAsset`) | once: the client downloads them before the world opens and caches them on disk by content |
| Things on screen | map markers (`TextureMarker`, `TextMarker`, `ShapeMarker`, `LineMarker`) | with the world |
| Motion | world processors | with the world, as code |
| Live values | signals (`SyncVariableCallPacket`) | when a value changes |

World processors also run on the client. The library turns formulas such as `orbit(20, spin(120))` into
processor code that moves the markers, so each client plays the scene at its own frame rate and the server
sends nothing for motion. The server works out the same formula when it needs to know where a moving
hotspot is.

## Install

```kotlin
repositories { maven("https://maven.x-core.org/releases") }

dependencies { implementation("org.xcore:xcore-scene:0.1.0") }   // shade it into the plugin
```

## Use

```java
Scene scene = new Scene();
Signal.Num online = scene.number("online", 0);
Signal.Text map = scene.text("map", "...");

Group planet = scene.root().group().orbit(20, Expr.spin(120));    // a circle in two minutes
planet.sprite(Image.png("lava", bytes)).size(8).rotate(Expr.spin(40));
planet.label("[scarlet]PvP").at(0, 6).size(1.5);
planet.label(map, "  ", online).at(0, -6);

// Seen by each player on their own; the server takes no part.
Expr near = scene.viewerDistance(planet).below(6).eased(6);
planet.ring(5).stroke(0.2).color("ff6b5e").alpha(near);

planet.hotspot(4).onTap(player -> Call.connect(player.con, host, port));

Events.on(WorldLoadEvent.class, event -> stage = Stage.install(scene, centerX, centerY));

stage.set(online, 12);              // for everyone, also those who join later
stage.set(player, online, 13);      // for one player
stage.close();
```

- **`Group`** moves, turns, scales and fades what is in it. Groups nest. On a map with lighting, what is in a
  `glowing()` group stays bright.
- **`Sprite`, `Label`, `Ring`, `Beam`**: a picture, text, a polygon or arc, a line. What is added later is
  drawn on top. `Image.game("flare")` uses a sprite the game already has.
- **`Expr`** is a number that changes: `spin`, `wave`, `cycle`, `entrance`, a signal's `value()`, and
  arithmetic on them. `within` and `pulse` pick a part of a longer cycle; `eased` and `steady` make a
  signal that jumps move smoothly.
- **`Hotspot`** calls the server when a player flies in, flies out or taps.

## Limits

- Install a scene in a `WorldLoadEvent` handler, before players receive the world. One scene per world.
- The map's rules must not turn world processors off (`disableWorldProcessors`).
- A picture is at most 2000 px on a side. Keep all of them together under about 2 megapixels, so that they
  fit one 2048x2048 atlas page.
- The client cannot fade text. A label below half opacity shrinks instead.
- The processors stand on the first tiles from the bottom left corner that hold no building, in place of a wall
  if there is one. On a map without a border, cover them with a backdrop.
- In a world with pictures the game connects everyone anew on a map change. The stage keeps that quiet: players who
  came from the world before cause no `PlayerJoin`, and a `PlayerLeave` if they quit while it loads.
- Code that replaces the world's data assets while a scene is on has to call `stage.restoreImages()` after it.
- At most 3000 nodes. The hub has 374 markers and 9 processors.
- Hotspots cannot be in a group that follows the viewer: the server has one position for everyone.

## Run the hub

```bash
./gradlew :libs:xcore-scene:example-plugin:shadowJar
```

Put `libs/xcore-scene/example-plugin/build/libs/scene-hub.jar` into the `config/mods` folder of a v160
server, start it and type `hub` in its console. The first run writes `config/hub.json` with the XCore servers
at `127.0.0.1`. `host` is both what the hub pings and what the player's client connects to, so put public
addresses there.

## Tests

`./gradlew :libs:xcore-scene:test` compiles scenes and runs the code on the game's own processor
(`SceneFixture`).
