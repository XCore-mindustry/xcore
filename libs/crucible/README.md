# Crucible

Tests balance patches by fighting them out in the real Mindustry v160 engine, without a network, a
window or a clock. A fight of a few dozen units takes well under a second.

It answers two questions about a patch before players do:

- **Does it do what it says?** A misspelled field only gets a warning from the engine and has no
  effect. A turret told to aim at air units still shoots through them unless its ammo collides with
  them. Crucible reports both.
- **What does it change?** Every unit against every turret, and units against each other at equal
  price, now and with the candidate, against the figures the mode is meant to have.

The design, with the reasons behind it, is in HexedCore's
[`docs/crucible-design.md`](https://github.com/XCore-mindustry/HexedCore-plugin/blob/master/docs/crucible-design.md)
(in Russian).

## Using it

Crucible runs a plan:

```hjson
{
  seeds: 4                                  // fights per figure and tactic
  siege: {
    units: [retusa, minke, bryde]
    turrets: [
      {block: ripple, ammo: graphite, count: 4}
      {block: salvo, ammo: graphite, coolant: water, count: 4}
      {block: lancer, count: 4}             // needs only power
    ]
    parity: [1.1, 1.6]                      // price of the fleet that wins / price of the turrets
  }
  duels: {
    budget: 2400                            // price of each side, at least
    pairs: [[bryde, minke]]                 // the first is meant to win
    left: [0.1, 0.4]                        // share of its health it should have left
  }
}
```

```kotlin
// A source set of its own: nothing of it may end up in the plugin.
val balance by sourceSets.creating { compileClasspath += sourceSets.main.get().output; runtimeClasspath += sourceSets.main.get().output }

dependencies {
    "balanceImplementation"("org.xcore:crucible:<version>")
    // and Mindustry with Arc in the version the server runs
}

tasks.register<JavaExec>("crucible") {
    classpath = balance.runtimeClasspath
    mainClass = "org.xcore.crucible.Crucible"
    args("--mode", "org.example.MyMode", "--plan", "balance/plan.hjson",
        "--now", "balance/now", "--candidate", "balance/candidate", "--out", "build/crucible.md")
}
```

`--now` and `--candidate` take a copy of the server's `config` folder: `rules.hjson`,
`assets/patches` and `assets/content`. A folder of patches or one file works too. The candidate is
the whole new set, not an addition to the present one. Run it without arguments for every option.

A mode that changes the game by its own code implements `Mode`, and calls that code rather than a
copy of it:

```java
public final class MyMode implements Mode {
    @Override public void enter() { mobility.apply(); }
    @Override public void exit() { mobility.restore(); }
}
```

## Reading the report

- **Parity** is the price of the smallest fleet that takes the turrets down over the price of the
  turrets. Above 1 the defence pays off. `<0.30` means a single unit is enough, so the true figure is
  unknown but lower; use a longer row for large units. `>2.00` means no fleet tried was enough.
- A range such as `0.84–0.97` covers three tactics: units that close in, units that
  stop where an attack order stops them, and units that stay at the edge of their longest weapon. *mixed* means the tactic decides whether the target is met.
- Prices are item amounts weighted by the game's own item cost, upgrades included. They do not know
  how hard an item is to come by.
- Turrets never run out of ammo. Nobody repairs, retreats or mixes units. Trust the difference
  between two sets of patches more than any single figure.

## Repeatability

The same fight gives the same result, down to the last bit, in any process and after any other
fight. `Engine` resets what Mindustry keeps between games (its clock, entity ids, object pools and
lightning),
and units walk straight at the enemy instead of asking the path finder, which answers from its own
thread. Cells of a report are spread over processes, because the engine lives in static fields.
