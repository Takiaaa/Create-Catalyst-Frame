本文为**中文**介绍；Links to the introduction in **[English](README_EN.md)**.

![logo.png](src/main/resources/logo.png)

# 机械动力：触媒框架 (Create: Catalyst Frame)

一个为[机械动力（Create）](https://github.com/Creators-of-Create/Create)的鼓风机设计的附属模组：
触媒框架，可以向内填充具备`#fan_processing_catalysts/*`等标签的方块，
用以承担其鼓风机加工触媒的功能。

![img.png](img.png)

## 内容

本模组制作了多种形状的触媒框架：

| 方块 | 说明                                         |
| --- |----------------------------------------------|
| 触媒框架 | 边长16px，标准方块碰撞箱                     |
| 小型触媒框架 | 边长14px，碰撞箱缩小一圈，可用作替代空燃烧室 |
| 触媒框架板 | 类似伪装板，适合贴面放置                     |
| 触媒框架管 | 四面有阻挡的中空管道                         |

## 主要特性

- **更换内容物**：手持具备特定触媒标签的方块或流体桶，对空触媒框架右键即可填入其中；用空桶右键可取回内容物。
- **触媒兼容**：除原生 `fan_processing_catalysts/*` 标签外，还识别带 `c:dyes/*` 标签的染料流体（用于批量染色）与带 `passive_block_freezers` 标签的冷冻方块，适配那些未写入原生标签的模组。
- **内容物渲染**：存有内容物的触媒框架，将在框架内部渲染当前内容物。
- **辅助搭建**：触媒框架板和触媒框架管，可进行辅助延伸搭建。创造模式下，用空框架进行延伸搭建，会复制目标框架的内容物。
- **蓝图支持**：蓝图大炮的材料清单，会列出所需框架与对应内容物（流体与细雪等按桶计），而非已存有内容物的框架。
- **Jade 兼容**：安装 [Jade](https://modrinth.com/mod/jade) 时在抬头显示中显示框架内容物。

## 环境要求

- Minecraft 1.21.1
- NeoForge 21.1.x
- [机械动力 Create](https://modrinth.com/mod/create) 6.0.10 ~ 6.1.0（必需）
- Jade（可选，仅客户端）

## 许可

本项目采用 [MIT](LICENSE) 许可协议。