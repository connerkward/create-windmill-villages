# Create: Windmill Villages

Windmill hill villages (add-on to Tradewind: River and Canal Villages, `tradewind_canal_villages`): a plains village at the foot of a hill with Create windmills up the slope. Split out of River and Canal Villages (then canal-towns). Needs canal-towns, Lithostitched and Create. Mod id `tradewind_windmill_villages`.

Structure `tradewind_canal_villages:windmill_hill` (id unchanged, old worlds load), pieces `mill` and `hill_path`. Config `config/tradewind_windmill_villages-common.toml`: `windmillHills` (default false), `windmillChance` (0.5), `windmillLayout` (mixed). Without this mod canal-towns generates no windmill hills.

## Building

JDK 21. Put the jars of the two host mods in `libs/` (not tracked): `canal-towns-neoforge-1.21.1-0.6.0.jar` (River and Canal Villages) and `tradewind-lib-neoforge-1.21.1-0.3.0.jar` (Tradewind Lib), both from Modrinth. Then `./gw build` (or `./gradlew build`); the jar lands in `build/libs/`.

MIT licence. Source: https://github.com/connerkward/create-windmill-villages
