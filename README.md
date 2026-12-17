# MarbleFade

A NeoForge mod for Minecraft 1.21.1 that adds a twin golem boss fight.

https://www.youtube.com/watch?v=j3fUgSpJfEg (Video preview)

## The fight

- **Glacier** is the brawler. It swipes, stomps, tethers a target with an eye beam and slams them.
- **Ember** is the guard. It stays by Glacier, throws cinder spears and ignores projectiles.
- **MarbleFade** is the last stand. When one twin falls, the other takes its power if it is close enough.

Spawn both with the **Glacier & Ember Spawn Egg** from the creative spawn eggs tab. Only one boss fight can be active at a time.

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
