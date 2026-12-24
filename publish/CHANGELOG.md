# Changelog

Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Jar name: `create-windmill-villages-neoforge-1.21.1-<version>.jar`.

## 1.0.5 (NeoForge 1.21.1)
- Updated for the current Tradewind Lib and River and Canal Villages.

## 1.0.4 (NeoForge 1.21.1)
- New flag `razedWindmills` (default true): in a razed windmill hill village the mills are built as ruins (charred and collapsed, no bearing or sails, nothing assembles) through Tradewind Lib's ruin processor. With it off the mills stay intact even in a razed village. Needs Tradewind Lib 0.5.0 and River and Canal Villages 0.7.2.

## 1.0.2 (NeoForge 1.21.1)
- Windmill hills are on by default: installing the mod is the opt-in. Set `windmillHills = false` to turn them off.
- Built and tested against River and Canal Villages 0.7.0.

## [1.0.3]

### Changed
- Needs Tradewind Lib 0.4.0 (its mod id is now `tradewind_lib`) and River and Canal Villages 0.7.1. Built and tested against both.

## [1.0.1]

First public release. Split out of River and Canal Villages (then Tradewind: Canal Towns) 0.4.0 into its own mod; mod id `tradewind_windmill_villages`.

### Added
- Windmill hill villages: a plains or savanna village on a hill with Create windmills along the crest or up the slope, a footpath and gully bridges, in the style of the local village.
- Structure `tradewind_canal_villages:windmill_hill` and pieces `mill`, `hill_path` keep their ids so worlds saved before the split load.
- Config `config/tradewind_windmill_villages-common.toml`: `windmillHills` (false), `windmillChance` (0.5), `windmillLayout` (mixed).

### Notes
- Requires Create, Lithostitched, Tradewind Lib and River and Canal Villages.
- The build no longer tracks build output in the source repository.
