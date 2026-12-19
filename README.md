# MarbleFade

A NeoForge mod for Minecraft 1.21.1 that adds bosses: a golem twin fight, a chained lone golem, a fallen angel and a spider queen mini boss.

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

### Rodovia, The Fallen Angel

A blindfolded, winged angel who never walks: she hovers and fights with light.

- **First phase:** bursts lines of light out of the ground, throws halos, calls down spears that hunt their target and make it float, and marks circles on the ground that detonate after four seconds.
- **Half health:** she brings out her second arm. She throws more halos, twice the spears, charges her circles faster and closes a cage of lasers that is safe only if you hold still. Her ground bursts come quicker, two crossing lines at a time.
- **40% health:** three shields rise and circle her.
- **20% health:** she teleports around her target firing beams, joined by two copies of herself.
- **Second phase, Anastasia:** instead of dying, she falls and returns bleeding, on foot, with broken wings. She backs away, teleports and slams the ground with her fist, and fires red beams. Copies follow each slam: two leap from her sides to repeat it, or three surround you, run round you and dash in one at a time. Darkness closes in while she hangs in the air charging her barrage. At half health she also dashes in to punch, closes red laser cages that change shape, and leads her copies in diving slams. At 20% health she rises into the sky while copies of her fire red beams down, moving between three volleys.

Spawn her with the **Rodovia Spawn Egg** from the creative spawn eggs tab. Her attacks never change blocks.

### Spider Queen (mini boss)

A broodmother twice the size of a spider. She never bites.

- **Web:** she rears up and spits web. A hit deals damage and holds you in place for three seconds, while she backs away. A shield blocks it.
- **Brood:** every tenth hit she takes calls three small, fast green cave spiders and one big armored spider. No new brood comes while any of them are left.
- Her young vanish after 45 seconds, or when she dies.

Spawn her with the **Spider Queen Spawn Egg** from the creative spawn eggs tab. Her attacks never change blocks.

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.229 or newer
- Java 21

## Building

```
./gradlew build
```

The mod is written to `build/libs/Marblefade.jar`. To start a development client, run `./gradlew runClient`.

## Project layout

Each boss has its own folder, and `shared` holds what more than one of them uses.

| Part | Glacier and Ember | Harrow | Rodovia | Spider Queen |
| --- | --- | --- | --- | --- |
| Code, in `src/main/java/com/example/marblefadegolem/` | `glacier/` | `harrow/` | `rodovia/` | `spiderqueen/` |
| Models, textures and sounds, in `src/main/resources/assets/marblefadegolem/` | `.../glacier/` | `.../harrow/` | `.../rodovia/` | `.../spiderqueen/` |
| Blockbench sources | `models/glacier/` | `models/harrow/` | `models/rodovia/` | `models/spiderqueen/` |
| Generator scripts | `tools/glacier/` | `tools/harrow/` | `tools/rodovia/` | `tools/spiderqueen/` |

Inside each code folder, `entity` is how the boss behaves, `client` is how it looks, and `registry` is what it adds to the game. Rodovia's classes are named `Seraph*`, her first name.

## Models and textures

After editing a Blockbench source, regenerate the game files with Python. The converter puts them in the folder of the boss the source belongs to:

```
python tools/shared/convert_bbmodel.py "models/glacier/evil golem .bbmodel"
python tools/glacier/convert_skeleton.py models/glacier/golem_1.bbmodel
python tools/glacier/make_rage.py
python tools/glacier/make_ember_rage.py
python tools/shared/convert_bbmodel.py models/harrow/evilpumpkingolem.bbmodel evilpumpkingolem
python tools/shared/convert_bbmodel.py models/rodovia/seraph.bbmodel seraph
python tools/shared/convert_bbmodel.py models/spiderqueen/webshot.bbmodel webshot
python tools/shared/convert_bbmodel.py models/spiderqueen/webwrap.bbmodel webwrap
python tools/spiderqueen/make_skins.py
```

## License

All Rights Reserved.
