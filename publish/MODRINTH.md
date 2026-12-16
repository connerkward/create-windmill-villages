# Modrinth listing: Create: Windmill Villages

Field values for the project and version forms (the upload script reads `publish.json`).

## Project
- Title: Create: Windmill Villages
- Slug: `create-windmill-villages`
- Summary: A plains village climbs a hill topped with working Create windmills, with a path and bridges up the slope. Add-on to River and Canal Villages; on by default, one config switch to turn it off.
- Project type: mod; categories: worldgen; environment: client optional, server required
- License: MIT. Source: https://github.com/connerkward/create-windmill-villages

## Description

A hill, a village at its foot and a row of windmills turning on the crest.

**Create: Windmill Villages** adds windmill hill villages to your world. A plains or savanna village is raised up a hill; Create windmills stand along the crest or step up the slope (three or four, none in another's wake), joined by a footpath that crosses gullies on small bridges. Houses and mills take the look of the biome's village, so a desert hill has desert mills.

## Features
- **A hill of working mills.** Real Create windmills, not scenery. Mills keep clear of the village houses and stand above their roofs.
- **Two layouts.** `crest` puts one line of mills along the ridge, `slope` alternates them up the hill, `mixed` picks one per hill.
- **Fits the village.** Mills, granary and the miller's cottage come in a style for each village palette: plains, desert, savanna, snowy, taiga, jungle, swamp, mesa, mountain, beach and more.
- **Old worlds load.** The structure keeps its id `tradewind_canal_villages:windmill_hill`.

## Requirements
- Minecraft 1.21.1, NeoForge.
- [Create](https://modrinth.com/mod/create) 6.0 or newer.
- [Lithostitched](https://modrinth.com/mod/lithostitched) 1.8 or newer.
- [Tradewind Lib](https://modrinth.com/mod/tradewind-lib) 0.3.0 or newer.
- [River and Canal Villages](https://modrinth.com/mod/river-and-canal-villages) 0.6.0 or newer.
- Install on the server (and on a client that joins a singleplayer world). New chunks only.

## Config
`config/tradewind_windmill_villages-common.toml`
- `windmillHills` (default `true`): windmill hills generate in new chunks. Set it to `false` to turn them off.
- `windmillChance` (0.5): how often a plains village cell is tried as a hill; the site test runs after the roll.
- `windmillLayout` (`mixed`): `crest`, `slope` or `mixed`.

## Good to know
- Split out of River and Canal Villages 0.4.0; its windmill config keys moved here with their names.
- Windmills only appear in chunks generated after you turn them on.
