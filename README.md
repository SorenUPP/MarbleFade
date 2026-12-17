# MarbleFade

A NeoForge mod for Minecraft 1.21.1 that adds golem bosses: a twin fight and a chained lone golem.

## Bosses

### Glacier & Ember

- **Glacier** is the brawler. It swipes, stomps, tethers a target with an eye beam and slams them.
- **Ember** is the guard. It stays by Glacier, throws cinder spears and ignores projectiles.
- **MarbleFade** is the last stand. When one twin falls, the other takes its power if it is close enough.

Spawn both with the **Glacier & Ember Spawn Egg** from the creative spawn eggs tab. Only one twin fight can be active at a time.

### Harrow, Disciple of Glacier

A much weaker, chained follower of Glacier.

- **First phase:** punches, sweeps, and tears a crystal from its back to slam the ground.
- **Second phase** (half health): screams, turns dark red and draws a great sword from its back. It cleaves, swipes, slides in a full spin and drives the blade into the ground. Its ground slams cause Wither.

Spawn it with the **Harrow Spawn Egg** from the creative spawn eggs tab. Its attacks never change blocks.

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.268 or newer
- Java 21

## Building

```
./gradlew build
```

The mod is written to `build/libs/Marblefade.jar`. To start a development client, run `./gradlew runClient`.

## Project layout

Each boss has its own folder, and `shared` holds what more than one of them uses.

| Part | Glacier and Ember | Harrow | Rodovia |
| --- | --- | --- | --- |
| Code, in `src/main/java/com/example/marblefadegolem/` | `glacier/` | `harrow/` | `rodovia/` |
| Models, textures and sounds, in `src/main/resources/assets/marblefadegolem/` | `.../glacier/` | `.../harrow/` | `.../rodovia/` |
| Blockbench sources | `models/glacier/` | `models/harrow/` | `models/rodovia/` |
| Generator scripts | `tools/glacier/` | `tools/harrow/` | `tools/rodovia/` |

Inside each code folder, `entity` is how the boss behaves, `client` is how it looks, and `registry` is what it adds to the game. Rodovia's classes are named `Seraph*`, her first name.

## Models and textures

After editing a Blockbench source, regenerate the game files with Python. The converter puts them in the folder of the boss the source belongs to:

```
python tools/shared/convert_bbmodel.py "models/glacier/evil golem .bbmodel"
python tools/glacier/convert_skeleton.py models/glacier/golem_1.bbmodel
python tools/glacier/make_rage.py
python tools/glacier/make_ember_rage.py
python tools/shared/convert_bbmodel.py models/harrow/chainedgolem.bbmodel chainedgolem
python tools/shared/convert_bbmodel.py models/rodovia/seraph.bbmodel seraph
```

## License

All Rights Reserved.
