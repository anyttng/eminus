# Eminus

A NeoForge and Fabric client mod that draws terrain far beyond the game's render distance. Eminus keeps a low-detail (LOD) copy of every chunk the client has seen and draws it behind the game's own terrain.

*Eminus* is Latin for "from afar".

## Versions

- Minecraft **26.3**, **26.2**, **26.1.2** and **1.21.1**
- NeoForge
- Fabric Loader with Fabric API

## Status

Runs on both of the game's backends, OpenGL and Vulkan. Sodium is supported on both loaders. Under an Iris or Vitrail shader pack, LOD is drawn over the pack's finished frame. An Iris pack that ships the [shader-pack contract](docs/shader-pack-contract.md) shades it itself. PC only, Android launchers aren't supported.

## For mod developers

`com.eminus.api.v1` is the client-side surface for other mods. It answers whether LOD runs and why it was refused, how far it reaches, and whether it has settled for the camera. It also draws boxes another mod hands it, such as waypoints or claim borders, at every distance out to LOD's edge.

How to depend on it and what each member answers is in [docs/modding.md](docs/modding.md).
