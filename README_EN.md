This is the **English** introduction; 前往 **[中文](README.md)** 介绍页。

![logo.png](src/main/resources/logo.png)

# Create: Catalyst Frame v1.0.2

Provides a variety of "Catalyst Frames" for the [Create](https://github.com/Creators-of-Create/Create) fan catalysts.
A Catalyst Frame is a block that can be filled with any catalyst, and then takes over that catalyst's function in fan processing.

![img.png](img.png)

## Contents

The mod provides several shapes of catalyst frames:

| Block | Description |
| --- | --- |
| Catalyst Frame | 16px per side, standard block collision box |
| Small Catalyst Frame | 14px per side, collision box shrunk by one ring; can be used in place of an empty blaze burner |
| Catalyst Frame Panel | Similar to framed panels, suited to being placed flat against a surface |
| Catalyst Frame Duct | A hollow duct with blocking walls on four sides |
| Bodiless Catalyst Frame | No collision box, no obstruction to dropped items |

## Features

- **Changing contents**: right-click an empty catalyst frame while holding a fan-catalyst block or a bucket of catalyst fluid to fill it; right-click with an empty bucket to take the contents back out.
- **Catalyst compatibility**: adapts by reverse-capturing the catalyst decision logic plus special checks, so it is compatible with the vast majority of fan-catalyst blocks and fluids.
- **Multi-attribute catalysts**: when one piece of contents matches several catalyst types, they do not conflict — all of them take effect (up to 4).
- **Content rendering**: a catalyst frame holding contents renders the current contents inside the frame.
- **Assisted building**: Catalyst Frame Panels and Catalyst Frame Ducts support assisted extending placement. In creative mode, extending with an empty frame copies the contents of the target frame.
- **Blueprint support**: the material checklist of the Schematicannon lists the required frame together with its contents (fluids, powder snow and the like are counted as buckets) instead of a frame that already holds contents.
- **Jade compatibility**: with [Jade](https://modrinth.com/mod/jade) installed, the contents of the frame are shown in the HUD.

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.x
- [Create](https://modrinth.com/mod/create) 6.0.10 (required)
- Jade (optional, client only)

## License

This project is licensed under the [MIT](LICENSE) license.