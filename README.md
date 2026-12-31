# Dragons (Skywyrms)

A Minecraft mod: tame, saddle, ride and breed eight elemental dragons – fire, frost, lightning, venom, void, water, stone and wind – and cross them into 56 hybrids.

**Download:** [CurseForge – Dragons](https://www.curseforge.com/minecraft/mc-mods/dragonss)

- **Loaders:** Fabric (with Fabric API), Forge, NeoForge
- **Minecraft:** 1.20 – 1.20.6, 1.21 – 1.21.11, 26.1 – 26.4.1 (74 jars, one per loader and version; Forge and NeoForge 26.4 and 26.4.1 as beta)
- **Mod id:** `skywyrms`

## Features

- Eight dragons with their own model, animations, voice and ability (Fire Breath, Frost Breath, Lightning Strike, Venom Spit, Void Blink, Tidal Jet, Boulder Toss, Gale Breath)
- A skeleton under every dragon: walk, trot and gallop with paws that stay where they land and follow steps and uneven ground; wings with three fingers; tail, neck and wing skin that swing and settle
- Real flight: take off, steer where you look, bank, sprint, power-dive, land
- Breeding with golden apples, dragon eggs that incubate, hatchlings that grow up
- Genetics: two elements per dragon, 56 hybrids, inherited stats
- The ridden dragon bites on the attack key (left mouse button), at no cost of energy
- The Dragon Horn: calls your dragons from afar and from other dimensions; blown while sneaking it gives all of them one order
- Dragon armor (iron, gold, diamond, netherite) and saddlebags, made with dragon scales – which tamed dragons also shed now and then
- Wild dragons in fitting biomes – some of them hostile
- Tamed dragons follow you, stay, or roam around a spot (sneak + right-click switches)
- A large config (`config/skywyrms.json`): taming and food items, stat multipliers, ability switches, riding and saddles on/off, hostile dragons, despawning and more

## Building

The source is one tree for all targets; lines between `//#if MC >= 12102` … `//#endif` are picked per Minecraft version by `build/preprocess.py`.

```
python3 build/build.py --all                    # all release jars -> dist/jars/
python3 build/build.py --loader fabric --mc 1.21.1
```

Needs Python 3, a JDK 25 (`SKYWYRMS_JDK25`) and Gradle 9.7+ (`SKYWYRMS_GRADLE`). Fabric targets are built with Loom; Forge and NeoForge targets reuse the Minecraft jar from Loom's cache, so the Fabric target of the same Minecraft version is built first.

## Layout

- `src/common` – the mod (entities, AI, abilities, rendering, config)
- `src/fabric`, `src/forge`, `src/neoforge` – loader entry points
- `src/resources` – models, textures, sounds, language, data
- `build/` – build scripts and per-target metadata
- `dist/changelog_*.md` – release notes

## License

Code: [MIT](LICENSE). Since 2.0.6 all sounds are the mod's own files (`src/resources/common/assets/skywyrms/sounds`); it no longer plays Minecraft's creature sounds for the dragons' voices.
