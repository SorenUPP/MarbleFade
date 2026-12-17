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

## Models and textures

The Blockbench sources are in the project root. After editing them, regenerate the game files with Python:

```
python tools/convert_bbmodel.py "evil golem .bbmodel"
python tools/convert_skeleton.py golem_1.bbmodel
python tools/make_rage.py
python tools/make_ember_rage.py
```

## License

All Rights Reserved.
