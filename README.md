# 魔女化（Monvhua）

[![Version](https://img.shields.io/badge/version-1.0.14-blue.svg)](https://github.com/l4nternnn/monvhua-effect/releases)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.8-62B47A?logo=minecraft&logoColor=white)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Loader-Fabric-DBB69B)](https://fabricmc.net/)
[![License](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

> 把「魔女化」做成可量化阶段的 Minecraft 模组：一条计分板控制玩家的魔女化进度，角色 tag 决定他是谁，
> 再围绕阶段数值挂上千里眼、模仿、搬运、身体部件、镜像、重力、绘画、穿墙等一整套能力。
> **客户端与服务端都必须安装。**

- 模组 ID `monvhua`｜当前版本 `1.0.14`｜作者 kuilunfuzhe、shushuwonie
- 仓库：<https://github.com/l4nternnn/monvhua-effect>

## 架构总览

![魔女化 Monvhua 架构](architecture/monvhua-architecture.png)

横轴是「玩家 → 客户端入口 → 网络层 → 服务端入口」的主链路，节点上标注了对应源码位置；
另有[可交互版本](architecture/monvhua-architecture.html)（明暗主题、节点与路线检索、导出）。

---

## 1. 环境要求

| 项目 | 版本 | 说明 |
| --- | --- | --- |
| Minecraft | `1.21.8` | 声明为 `~1.21.8` |
| Fabric Loader | `>= 0.16.0` | 开发环境使用 `0.19.2` |
| Fabric API | `0.136.1+1.21.8` | 必需 |
| Modern UI | CurseForge `modern-ui` | **硬依赖**，缺失无法启动（GUI 框架） |
| Java | `21` 或更高 | 编译目标为 Java 21 |
| 运行环境 | 客户端 + 服务端 | 同一个 jar，两端都要装 |

### 可选与兼容

| 模组 | 关系 | 说明 |
| --- | --- | --- |
| GeckoLib `5.2.2` | 本地 jar 参与编译 | 骨架身体部件与命令面板的几何动画 |
| Sodium | **客户端事实硬依赖（未声明）** | 传送门模块有 3 个 mixin 直接指向 Sodium 类，位于必需配置中且没有 `@Pseudo` 回退 |
| Iris | 运行时可选 | 镜像与传送门使用兼容 mixin。墙面绘画和贴图预览在检测到 Iris 时注册到实体半透明着色器，已验收 Iris 1.9.6 |
| Axiom | 可选（仅编译期） | 区域提示的选区集成与编辑器中文字体修复 |
| Entity Model Features (EMF) | 可选 | 搬运抱姿的上半身动画兼容 |
| Distant Horizons | 可选 | 镜像渲染时暂停 LOD（纯反射，无 mixin） |
| Better Command Block UI | 可选（仅编译期） | 命令面板指令编辑器增强 |

> 未安装 Sodium 的客户端很可能直接崩溃（未实测）。反转载入相关的 3 个 Sodium mixin 带 `@Pseudo`，缺少时可安全跳过。

---

## 2. 安装

1. 从 [Releases](https://github.com/l4nternnn/monvhua-effect/releases) 下载 `monvhua-<版本>.jar`。
2. **客户端**与**服务端**的 `mods/` 目录各放一份。
3. 确认已安装上表的必需依赖（Fabric API、Modern UI）。
4. 启动服务端后，管理员需要**手动创建计分板**（模组不会自动创建）。

---

## 3. 快速开始：计分板、角色与阶段

### 3.1 创建计分板

模组**只读取**名为 `monvhua` 的计分板目标。目标不存在时，对应玩家的阶段逻辑会被整体跳过。

```mcfunction
/scoreboard objectives add monvhua dummy 魔女化
/tag @s add ema
/scoreboard players set @s monvhua 45
```

### 3.2 角色 tag

角色由玩家 tag 决定，共 14 个：

| tag | 角色 | tag | 角色 |
| --- | --- | --- | --- |
| `ema` | 樱羽艾玛 | `yalisa` | 紫藤亚里沙 |
| `cero` | 二阶堂希罗 | `noa` | 城崎诺亚 |
| `nnk` | 黑部奈叶香 | `anan` | 夏目安安 |
| `mago` | 宝生玛格 | `yuki` | 月代雪 |
| `leiya` | 莲见蕾雅 | `mll` | 冰上梅露露 |
| `milya` | 佐伯米利亚 | `coco` | 泽渡可可 |
| `sherry` | 橘雪莉 | `hanna` | 远野汉娜 |

### 3.3 阶段阈值

分数每 20 tick 读取一次，映射到 8 个显示阶段：

| # | 阈值 | 枚举 | 显示名 | 类别 | 颜色 |
| --- | --- | --- | --- | --- | --- |
| 1 | `0` | `SANE` | 神智清醒 | BENEFICIAL | `#55FF55` |
| 2 | `10` | `TAINTED` | 略染污浊 | BENEFICIAL | `#00AA00` |
| 3 | `25` | `LIGHT` | 轻度魔女化 | NEUTRAL | `#FFFF55` |
| 4 | `45` | `MEDIUM` | 中度魔女化 | NEUTRAL | `#FFAA00` |
| 5 | `60` | `HIGH` | 高度魔女化 | HARMFUL | `#FF5555` |
| 6 | `70` | `SEVERE` | 重度魔女化 | HARMFUL | `#AA0000` |
| 7 | `80` | `PROTO_WITCH` | 准魔女 | HARMFUL | `#FF55FF` |
| 8 | — | `WITCH` | 魔女 | HARMFUL | `#AA00AA` |

> 第 8 阶段**无法靠分数达到**：分数 ≥ 80 且带 `MonvhuaFull` tag 时才晋升。
> 子系统配置用的是另一套编号（`stages` 数组为 **1–7**，区间 `0-9 / 10-24 / 25-44 / 45-59 / 60-69 / 70-79 / 80-100`）；
> 且**阶段并非全局门槛**，只有重力（抓方块群需 ≥ 6）、模仿、镜像等少数系统读分数，附身、传送门、秋千、牵手、绘画等完全不看。

### 3.4 显示用状态效果

注册了 **112 个纯显示状态效果**（14 角色 × 8 阶段），ID 为 `monvhua:<角色>_<阶段>`，如 `monvhua:ema_5`。
它们只有图标、没有药水逻辑，全部无限时长；阶段变化时替换旧效果并推送提示与角色台词。

### 3.5 其他会被识别的 tag

| tag | 作用 |
| --- | --- |
| `MonvhuaFull` | 分数 ≥ 80 时晋升第 8 阶段；创造级飞行的前置 |
| `Silenced` | 禁用部分物品（千里眼、昔今之镜、重力魔杖、附身、穿墙），不是全局禁魔 |
| `Healed` | 幻想字幕系统视为分数 0 |
| `kebao` | 允许抱起他人（非创造模式） |
| `qiangzhiai` / `strong_power` | 大幅降低被抱者的挣脱难度 |
| `kaibao` | 非创造模式下打开他人背包 |
| `dead_body` / `dead_part` | 身体部件死亡掉落 |
| `save_backpack` | 热背包存档的默认归档对象（带此 tag 者死亡时被抢救） |
| `ui_edit` | 允许同步命令面板配置 |
| `eye_ignore`（实体 tag） | 千里眼自动标记时忽略该实体 |
| `monvhua_avatar:<key>` | 活动气泡使用的角色头像 |

---

## 4. 系统总览

| 系统 | 一句话说明 | 主要触发方式 |
| --- | --- | --- |
| 魔女化阶段 | 计分板驱动 112 个显示效果、阶段提示与角色台词 | 计分板 + tag |
| 千里眼 | 标记实体与锚点、观看目标视角、洞察印记与能量管理 | `monvhua:clairvoyance`、`V` 键 |
| 补魔法 | 按玩家标签自动补发魔法物品 | `player` 和规则标签，输入 `/magic` 配置 |
| 视线诱导 | 用魔法棒制造视线焦点，强迫被标记实体看向焦点 | `monvhua:magic_stick` 长按右键 |
| 模仿 | 扮演 15 个角色（含「典狱长」）、声波震荡与静音 | `monvhua:imitate_book` |
| 搬运 | 抱起玩家／生物，含完整的抱姿、相机与渲染重定向 | 潜行空手右键生物 |
| 身体部件 | 6 个部位方块：死亡掉落、拾取、放置、合并、换肤 | 方块物品 + 死亡掉落 |
| 骨架部件 | GeckoLib 驱动的骨骼身体部件，支持关节 bend 姿态 | 方块 + 姿态命令 |
| 身体姿态编辑器 | 3D 姿态编辑、预设、世界放置与预览 | `B` / `P` 键 |
| 动作系统 | JSON 驱动的动作、触发器与时间线引擎 | `J` 键 + 命令 |
| 镜像 | 第三人称镜像视口，用 FBO 重新渲染世界（实现上为单视口） | `monvhua:mirror_of_then_and_now` |
| 重力 | 定向受力／表面行走两种逻辑、区域重力与反转区域，配套倒置方块／流体渲染 | `monvhua:gravity_wand`、Ctrl+滚轮、Ctrl+中键 + 命令 |
| 传送门 | 框架围成的成对光门，另有远程区块推流视图 | 方块 + 界面 |
| 绘画与涂鸦 | 在方块面、玩家皮肤与模型上逐像素绘制、图片导入 | 画笔／喷漆罐／油漆桶 |
| 画板 | 可放置的两格高像素画板，自带完整绘制界面 | `monvhua:drawing_board` |
| 文字区域 | 2D HUD 文字组与背景图；区域与配置来自服务端 | 进入区域自动播放 / `U` 键 → 配置面板 |
| 区域提示 | 自定义区域、进入提示、线框与自定义 HUD | `monvhua:area_tip_stick` |
| 活动气泡 | 聊天／写字／开箱／吃东西／睡觉时的头顶气泡与头像 | 自动 |
| 命令面板 | 手持面板物品执行指令、显示玩家状态 | `monvhua:command_panel` |
| 箱子映射 | 入口箱与源箱永久绑定，远程开箱 | `monvhua:chest_link` |
| 秋千 | 用组装棒把绳索＋座位结构收成可摆动的秋千实体 | `monvhua:assemble_stick` |
| 穿墙／隐秘 | 长按右键进入相位状态：清空碰撞形状穿过方块。**不含隐身** | `monvhua:through` 长按右键 |
| 附身 | 用附身棒夺取另一名玩家的控制权 | `monvhua:possession_wand` |
| 牵手 | 双人刚性牵手，客户端改用烘焙刚体手臂 | 鼠标中键（潜行） |
| 幻想字幕 | 按阶段推送幻想台词、乱码与负面效果 | 被动 |
| 消散 | 噪声扫描逐像素消融，结束时击杀 | 命令 |
| 故障／玩家故障 | 故障平面随机闪烁、玩家模型碎片抖动 | 命令 |
| 黑洞 | 自定义着色器引力透镜方块 | 放置 `monvhua:block_hole` |
| 植物魔法 | 催熟周围作物、搬运树叶、放置蜘蛛网 | `monvhua:plant_wand` |
| 受伤出血 | 受伤时的出血、血渍与蝴蝶粒子表现 | 被动 |
| 热背包存档 | 按 tag 批量保存／恢复玩家状态，并抢救死亡 | 命令 |
| 玩家列表限制 | 限制生存／冒险玩家的 Tab 列表可见性 | 命令 |
| 气泡头像编辑 | 活动气泡头像的位置／缩放／风格编辑 | 配置面板 |

---

## 5. 玩家操作手册

### 5.1 按键绑定

按键注册在分类 `category.monvhua` 下，可在原版按键设置里修改。

| 默认键 | 翻译键 | 作用 | 限制 |
| --- | --- | --- | --- |
| `U` | `key.monvhua.config` | 打开配置中心（10 个系统页 + 阶段区间 + UI 缩放） | 仅创造模式 |
| `V` | `key.monvhua.mark` | 按主手物品分派：模仿物→区域标记；千里眼→标记实体／放置锚点；魔法棒→视线诱导；其他→查看他人背包 | 部分分支限创造 |
| `B` | `key.monvhua.body_pose_editor` | 打开身体姿态／模型编辑器 | 部分分支限创造 |
| `P` | `key.monvhua.body_pose_world_preview` | 切换身体姿态世界预览／放置模式 | 仅创造模式 |
| `J` | `key.monvhua.action_editor` | 打开动作编辑器 | 仅创造模式 |
| 鼠标中键 | `key.monvhua.hold_hands` | 牵手（需潜行，且准星命中另一名玩家） | — |
| `←` | `key.monvhua.command_panel_previous` | 命令面板上一入口（需面板 UI 可见且主手持有面板） | — |
| `→` | `key.monvhua.command_panel_next` | 命令面板下一入口 | — |

> `key.monvhua.config`、`command_panel_previous`、`command_panel_next` 三个翻译键在语言文件中缺失，会显示原始键名。

整合的希罗的魔法（hiromagic）另注册两个按键：`V` 打开魔法轮盘（`key.hiromagic.wheel`），鼠标侧键 5 释放魔法（`key.hiromagic.cast`）。它们与 `monvhua:mark` 等原有按键分开保存；同键事件由 hiromagic 的同键分发 Mixin 补发，原版按键系统只分发一个绑定的问题不会影响两边。

### 5.2 物品一览

> 这些物品**没有配方**，目前只能从创造模式物品栏获取；自定义分组为 `monvhua:main_group`。

| 物品 ID | 名称 | 用途 |
| --- | --- | --- |
| `monvhua:clairvoyance` | 千里眼 | 打开千里眼界面；受每日次数限制；带 `Silenced` 时被拒绝 |
| `monvhua:imitate_book` | 模仿之书 | 打开模仿界面 |
| `monvhua:magic_stick` | 视线诱导魔法棒 | 长按右键制造视线焦点 |
| `monvhua:mirror_of_then_and_now` | 昔今之镜 | 开启／关闭镜像视口；需充能成功才有次数 |
| `monvhua:gravity_wand` | 重力魔杖 | 右键方块面选面、潜行作用于自身、非潜行抛掷方块群；Ctrl+滚轮调力 |
| `monvhua:gravity_debug_stick` | 重力调试棒 | 区域场调试：右键放置与移动、持有时 `B` 打开调试界面 |
| `monvhua:area_tip_stick` | 区域提示棒 | 两次右键预览并放置区域；潜行右键开配置 |
| `monvhua:plant_wand` | 肆意滋生 | 手持催熟作物；潜行右键搬运树叶；非潜行右键放置蜘蛛网柱 |
| `monvhua:assemble_stick` | 秋千组装棒 | 把附近结构组装成秋千 |
| `monvhua:through` | 穿墙 | 长按右键进入相位状态 |
| `monvhua:possession_wand` | 附身 | 右键另一名玩家夺取控制权 |
| `monvhua:chest_link` | 箱子映射器 | 分两次潜行右键登记源箱与入口箱，之后空手右键入口箱即可远程开箱 |
| `monvhua:command_panel` | 典狱长配置面板 | 手持执行指令、查看玩家状态；GeckoLib 开关动画 |
| `monvhua:paint_brush` | 画笔 | 逐像素绘制（≤100 像素，1 个颜色槽） |
| `monvhua:paint_spray_can` | 喷漆罐 | 同上，喷漆形态 |
| `monvhua:eraser` | 橡皮 | 擦除绘制内容 |
| `monvhua:paint_paper` | 画纸 | 承载导入图片生成的绘画数据（堆叠 64） |
| `monvhua:paint_bucket` | 油漆桶 | 绘画用方块，颜色存于 `CUSTOM_MODEL_DATA` |
| `monvhua:drawing_board` | 画板 | 放置两格高画板并打开绘制界面 |
| `monvhua:block_hole` | 黑洞 | 引力透镜视觉方块 |
| `monvhua:light_portal` / `monvhua:light_portal_frame` | 传送门／框架 | 搭建成对传送门 |
| `monvhua:torso`、`left_arm`、`right_arm`、`left_leg`、`right_leg`、`head` | 身体部件 | 放置为身体部位展示实体 |
| `monvhua:skeletal_*`（6 个） | 骨架身体部件 | GeckoLib 骨架版本 |

### 5.3 命令速查

`OP` = 需要权限等级 2；未标注者普通玩家可用（多数仍要求执行者是玩家）。

#### 尸体、法证与线索

尸体轮盘中的抱起、拖拽和离体部位拾起在选择后直接开始，无需等待持续物理休眠或再次点击。静态姿态首次接入物理时会同时提交搬运控制；手动冻结、时间轴、肢体分离、初始姿态生成及其他玩家占用期间仍保留操作限制。

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/mvclue open` | 玩家 | 打开当前案件的线索记录界面 |
| `/mvclue board` | 玩家 | 打开线索总结/世界面板界面 |
| `/mvclue craft` | 玩家 | 打开线索卡制作界面 |
| `/mvclue import_wounds` | 玩家 | 将当前可用的伤口记录导入线索记录 |
| `/mvclue share <card> <target>` | 玩家 | 使用 Showcase 将已拥有的线索卡分享给指定玩家；`card` 支持建议，`target` 支持玩家选择器 |
| `/mvclue read <card>` | 玩家 + 线索袋 | 从聊天链接直接打开有权阅读的线索卡 |
| `/mvclue receive <share>` | 玩家 + 线索袋 | 接收指定给自己的 Showcase 线索分享并直接打开记录 |
| `/mvclue case manage` | OP | 打开案件管理界面 |
| `/mvclue case add <id> <players>` | OP | 创建案件并加入参与者，每案最多 60 人 |
| `/mvclue case start <id> [<players>]` | OP | 开启已有案件并归还在线参与者的保管物品，或创建并开启新案件 |
| `/mvclue case start [<玩家选择器>]` | OP | 省略案件名，自动命名并创建开启；例如 `start @a`、`start @a[tag=prisoner]`，不填选择器则使用 `@a`。`experiment` 入口同样支持 |
| `/mvclue case members <id> <players>` | OP | 向案件追加参与者 |
| `/mvclue case rebind <id> <previous> <player>` | OP | 将原参与者的案件身份与线索接续给新玩家 |
| `/mvclue case close <id>` | OP | 关闭案件，把在线玩家持有的该案线索卡、空白卡和卡袋收入保管 |
| `/mvclue case close` | OP | 省略案件名，关闭当前案件；`experiment close` 同样支持 |
| `/mvclue case close_recording` | OP | 关闭当前案件并收回物资 |
| `/mvclue case delete <id>` | OP | 删除案件、线索记录及保管物品 |
| `/mvclue case list` | OP | 列出案件状态、参与人数和卡片数量 |
| `/mvclue case defaults <bags> <cards>` | OP | 设置默认卡袋和空白卡发放数量（1–64） |
| `/mvclue case give_bags <players> <count>` | OP | 发放案件卡袋 |
| `/mvclue case give_cards <players> <count>` | OP | 发放案件空白卡 |
| `/mvclue case reload` | OP | 重载案件记录预填配置 |
| `/mvclue experiment ...` | OP | 案件管理的实验入口，与 `/mvclue case ...` 使用相同操作 |

案件管理册的玩家输入框支持选择器和在线玩家名补全。留空的「参与者」和「接收者」按 `@a` 处理，发放仅面向当前案件成员。「新参与者」和「新玩家」需要明确指定。收回的物品保存在世界存档的 `data/monvhua_clue_case_inventory.json`，背包装不下的物品继续保管。重新开启案件或老玩家在案件开启时上线会尝试归还。新玩家可由管理员手动发放。
| `/monvhua-forensic-share <corpseId> <part> <evidenceId> <player>` | 玩家 | 将已收集的尸体伤口证据分享给玩家；前三个参数提供动态建议，目标支持原生玩家选择器 |
| `/mvforensics clean scene <center> <radius> <strength> <wash\|wipe> preview` | OP | 预览指定方法的血迹/法证清理结果 |
| `/mvforensics clean scene <center> <radius> <strength> <wash\|wipe> apply` | OP | 应用指定方法的血迹/法证清理（半径 0.1–16，强度 0–1） |
| `/monvhua-blood clear near <radius> preview` / `confirm` | OP | 以执行位置所在方块为中心清除血迹；整数半径 0–2048，范围为边长 2r+1 的立方体，preview 预览、confirm 执行 |
| `/monvhua-blood clear <from> <to> preview` | OP | 预览矩形区域内血迹清除 |
| `/monvhua-blood clear <from> <to> confirm` | OP | 确认清除矩形区域内血迹 |
| `/mvcorpse evidence place` / `/mvcorpse evidence place_board` | 玩家 | 在准星前放置个人线索总结面板或比较面板 |
| `/mvcorpse evidence place_at <x> <y> <z> <yaw> <pitch> <roll>` | OP | 在指定坐标和旋转放置个人面板 |
| `/mvcorpse evidence place_board_at <x> <y> <z> <yaw> <pitch> <roll>` | OP | 在指定坐标和旋转放置比较面板 |
| `/mvcorpse evidence remove <id>` / `/mvcorpse evidence clear_all` | 玩家 | 按 ID 移除面板或清除自己的全部面板 |
| `/mvcorpse evidence status` | 玩家 | 查看自己的面板数量和 ID |
| `/mvcorpse evidence for <player> ...` | OP | 代指定玩家放置或清除面板 |
| `/mvcorpse evidence clear_server` | OP | 清除全服世界面板 |

世界面板（含比较面板）可对准后**潜行 + 右键**修改位置和三个旋转角。案件管理中，编号留空后开启会按 `case_1` 至 `case_9` 循环生成默认编号，跳过已有案件；关闭时留空表示关闭当前案件。线索界面支持聊天键和命令键，发送或关闭聊天后返回原界面。水桶可冲洗命中方块及周围一圈（3×3×3 方块）内的血迹，水瓶需两次；成功冲洗后消耗水，创造模式沿用原版物品保留规则。

`/mvcorpse` 下的物理测试与姿态管理命令仅用于管理员开发测试：`/mvcorpse physics status` 查看状态，`auto on|off` 开关自动物理，`mode continuous|one-shot` 设置模拟模式，`test`/`test-motion <front|back|left|right|unknown>` 运行测试，`wake <target>` 唤醒持续模拟，`cancel <target>` 取消任务；`create-test`、`samples`、`apply`、`verify`、`clear` 等姿态文件操作需要开发开关 `monvhua.physicsCorpseDebug`。

客户端调试命令：`/monvhua-evidence-preview place|place_board|place_at|rotate|size|resolution|status|remove|clear_all` 管理世界线索面板；`/mvphysics preview list|samples|load|clear|status|inspect` 管理尸体物理预览，另可用 `mode model|wire|overlay`、`skin slim|debug|steve|self` 和 `marks on|off` 切换预览显示。

#### 阶段、千里眼与观看

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/clairvoyance_千里眼 clearanchors_清除锚点` | 玩家 | 清除自己的千里眼锚点 |
| `/clairvoyance_千里眼 clearanchors_清除锚点 <player>\|all_全部` | OP | 清除指定玩家或全部千里眼锚点 |
| `/clairvoyance_千里眼 viewmode_观看模式 [legacy_旧版\|modern_新版\|viewport_预览]` | 玩家 | 查询或切换千里眼观看模式 |
| `/clairvoyance_千里眼 viewlogic_显示逻辑 [six_六视角\|single_单视角]` | 玩家 | 查询或切换六视角／单视角 |
| `/clairvoyance_千里眼 resetcooldown_重置冷却 [<target>]` | 玩家（带 target 需 OP） | 重置视线诱导冷却 |
| `/clairvoyance_千里眼 clearmarks_清除诱导标记实体` | OP | 清除视线诱导的标记实体 |
| `/clairvoyance_千里眼 toggleimages_开关图片 <target>` | OP | 切换目标的图像显示 |
| `/clairvoyance_千里眼 toggleparticles_开关粒子 <target>` | OP | 切换目标的粒子显示 |
| `/watch_观看 [<target>]` | 玩家 | 观察准星指向的实体，或按名称查找；再次执行停止 |
| `/watch angle_角度 <yaw> <pitch> <distance\|reset_重置>` | 玩家 | 设置或重置观看相机偏移（距离 0.5–10） |

#### 身体部件、骨架与镜像

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/clairvoyance-body-give_肢体获取 <target> <source> <all_全部\|part> [slim_纤细]` | OP | 把来源玩家的身体部件给予目标玩家 |
| `/clairvoyance-body-give_肢体获取 <target> localskin_内置 <skinName> <all_全部\|part> [slim_纤细]` | OP | 使用内置皮肤生成身体部件 |
| `/clairvoyance-body-replace_肢体替换 localskin_内置 <skin> \| player_玩家 <name> [slim_纤细]` | OP | 替换周围 3 格内的部件展示实体 |
| `/clairvoyance-body-replace_肢体替换 split_分离` | OP | 把整体展示实体拆分为头、躯干与四肢 |
| `/clairvoyance-body-merge_肢体合并` | OP | 合并附近的部件展示实体 |
| `/clairvoyance-body-clear-inventory-entities_清除背包实体 [<radius>]` | OP | 清除附近背包中的部件实体（默认 4，范围 0.5–64） |
| `/monvhua-skeletal-pose_骨骼姿态 <pos> <pitch> <yaw> <roll>` | OP | 设置骨骼身体方块姿态（各轴 -180–180） |
| `/clairvoyance-mirror_镜像 set_设置 <1\|2> hspos_设定点 <pos>` | OP | 设置镜面槽位触发点 |
| `/clairvoyance-mirror_镜像 set_设置 <1\|2> mappos_映射点 <pos>` | OP | 设置镜面槽位映射点 |
| `/clairvoyance-mirror_镜像 set_设置 <1\|2> radius_半径 <radius>` | OP | 设置触发半径（1–200） |
| `/clairvoyance-mirror_镜像 remove_移除 <1\|2> \| clear_清除 \| list_列出所有` | OP | 移除槽位、清除全部或列出配置 |

#### 搬运、重力与秋千

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/carry-pose_搬运姿势 [princess_公主抱\|drag_拖拽\|toggle_切换]` | 玩家 | 查询、设置或切换抱姿 |
| `/carry-stamina-rate_搬运耐力倍率 [<amount>]` | OP | 查询或设置外部接口使用的抱人体力阈值（0–100），内置体力控制已停用 |
| `/carry-xp-rate_搬运经验倍率 [<amount>]` | OP | 上一命令的兼容别名 |
| `/monvhua-carry-pose-transform_搬运姿势变换 [princess\|drag] <set_设置\|add_追加\|reset_重置> …` | 玩家 | 设置／追加被抱实体的位移与旋转 |
| `/monvhua-carry-view-transform_搬运视角变换 [princess\|drag] <set_设置\|add_追加\|reset_重置> …` | 玩家 | 设置／追加被抱玩家的视角变换 |
| `/monvhua-gravity_重力 logic_逻辑 <force_强制\|surface_表面\|toggle_切换\|show_显示>` | OP | 设置、切换或查看重力逻辑（作用于所有在线玩家） |
| `/monvhua-gravity_重力 area_区域 create_创建 <radius> [<height>] <time>` | OP | 创建区域重力（半径／高度 1–256，时间为秒或 `wuxian`） |
| `/monvhua-gravity_重力 area_区域 clear_清除 <nearest_最近\|all_全部>` | OP | 清除最近或全部区域重力 |
| `/monvhua-swing diagnose <beam>` | OP | 只读诊断指定摆体梁位置 |
| `/monvhua-swing stats` | OP | 查看附近摆体结构、碰撞盒与缓存统计 |
| `/monvhua-swing restore` | OP | 恢复并移除最近的摆体结构 |
| `/monvhua-swing remove` | OP | 移除最近的摆体实体但不恢复方块 |

> 抱人与牵手没有聊天命令：抱人需**潜行 + 空手右键生物**，牵手需**潜行 + 鼠标中键**且准星命中另一名玩家。
> 传送门也没有命令：用 `light_portal_frame` 围出闭合矩形后右键激活，再在界面里把两个门命名成同一组。

#### 绘画、动作与消散

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/monvhua-graffiti_绘画 folder_文件夹` | OP | 创建并打开游戏目录下的 `graffiti/` 导入目录 |
| `/monvhua-graffiti_绘画 import_导入 <file>` | OP | 按原尺寸异步导入图片并生成画纸 |
| `/monvhua-graffiti_绘画 import_scaled_缩放导入 <scale> <file>` | OP | 按倍率导入（0.05–8.0，最多 25×25 张画纸） |
| `/monvhua-graffiti_绘画 allow_non_full_blocks_非完整方块绘画 [on\|off]` | OP | 查询或设置是否允许在非完整方块表面绘画 |
| `/monvhua-graffiti_绘画 clear_清除 grid_网格\|block_方块 <radius> [<center>]` | OP | 按方块半径清除（0–2048） |
| `/monvhua-graffiti_绘画 clear_清除 chunk_区块 <radius> [<center>]` | OP | 按区块半径清除（0–128） |
| `/monvhua-action_动作 reload_重载 \| list_列表 \| trigger_触发 <id> [<player>] \| enable_启用 <id> \| disable_禁用 <id>` | OP | 动作配置管理 |
| `/monvhua-dissolve_消散 <target> [<durationTicks>]` | OP | 开始消散效果（1–1200 tick） |
| `/monvhua-dissolve_消散 stop <target>` | OP | 停止消散 |

#### 故障、气泡、面板与存档

| 命令 | 权限 | 作用 |
| --- | --- | --- |
| `/monvhua glitch create <name> <from> <to>` | OP | 创建故障平面（单轴、面内边长 ≤ 64） |
| `/monvhua glitch start\|stop <name>` | OP | 启用／停用故障平面 |
| `/monvhua glitch remove <name> \| list` | OP | 删除或列出故障平面 |
| `/monvhua glitch set <name> density <0..1> \| rate <1..20> \| seed <long>` | OP | 调整密度、刷新间隔与随机种子 |
| `/monvhua playerglitch start\|stop\|limit <target> <fragments 1-256> <offset 0-0.12>` | OP | 玩家模型故障表现 |
| `/commandpanel reload` | OP | 重新加载命令面板配置 |
| `/commandpanel sync <targets>` | 创造 + `ui_edit` | 把自己的命令面板配置同步给目标玩家 |
| `/monvhua-bubble-size <multiplier> \| reset` | OP | 设置或重置气泡尺寸倍率（0.25–4） |
| `/monvhua-bubble-style <pixel\|default\|reset>` | OP | 设置气泡渲染样式 |
| `/monvhua-player-archive-save_玩家存档保存` | OP | 保存带 `save_backpack` tag 的在线玩家存档 |
| `/monvhua-archive save <tag>` | OP | 为带指定 tag 的在线玩家创建批次存档 |
| `/monvhua-archive apply <tag> [<timestamp>]` | OP | 恢复到最近批次或指定时间戳批次 |
| `/restrict_限制 playerlist_玩家列表 <true\|false>` | OP | 全局开关生存／冒险玩家的 Tab 列表限制 |

#### 仅客户端命令

| 命令 | 作用 |
| --- | --- |
| `/magic` | 打开补魔法配置面板，查看或编辑当前存档的补发规则 |
| `/monvhua-carry-debug-transform_搬运调试变换` | 输出抱姿、相机与矩阵调试信息并复制到剪贴板 |
| `/monvhua-carry-pose-transform_搬运姿势变换 …` | 客户端发送抱姿变换请求 |
| `/monvhua-carry-view-transform_搬运视角变换 …` | 客户端发送视角变换请求 |
| `/monvhua-textarea-reset_文字区域重置` / `/monvhua-text-reset_文字重置` | 清除本玩家的文字区域播放计数 |
| `/monvhua-swing-render-stats` | 输出摆体渲染统计 |
| `/clearentitypaint_清除实体画迹 [<targets>]` / `/clearplayerpaint_清除玩家画迹 [<targets>]` | 清除玩家皮肤上的绘画覆盖 |

### 5.4 补魔法

进入世界后在聊天栏输入 `/magic`。普通玩家可以查看规则。单人存档所有者和多人服务器权限等级达到 2 的玩家可以新增、修改和删除规则。

点击「新增规则」，填写玩家标签（如 `PracticeMagic`）和物品 ID（如 `minecraft:book`），然后保存。给玩家添加 `player` 和 `PracticeMagic` 两个标签。玩家存活、背包有空位且没有带 `is_magic:1b` 标记的物品时，服务端会补发一件。多个标签同时匹配时，优先使用列表中靠前的有效规则。启用有效规则后，服务端会清理重复的魔法物品和带标记的掉落物。

保存后立即生效。首次保存前使用数据包中的 `monvhua:magic_replacements.json`，可用 `/datapack list` 核对内置包 `monvhua:magic-refill`。保存后以当前存档的规则为准，删空规则后重启仍为空。多人同时编辑遇到冲突时，先刷新再编辑。

内置默认规则已把 `Floating`、`LiquidControl`、`Vision`、`Sandevistan`、`GrandWitch`、`guard` 等标签分别映射到对应的 hiromagic 魔法书，并保留 `Heal`、`Power`、`Perception` 的 hiromagic 映射；共 23 条规则，`monvhua` 的顺序以数据文件为准。

---

### 5.5 希罗的魔法（hiromagic，已整合）

原 hiromagic 1.0.0-r179 的全部内容已并入本模组，代码位于 `src/main/java` / `src/client/java` 的 `cn.blockforge.generated.modc6a83298` 包，入口类仍由 `fabric.mod.json` 注册为附加 main/client 入口。物品、方块、实体、状态效果、数据包和资源 ID 保持 `hiromagic:` 命名空间，因此现有命令、存档、数据包和 `magic-refill` 资源包无需改 ID；这些物品只保留在原 `hiromagic:main` 创造页（“希罗的魔法”），不并入 `monvhua` 的“魔法重构”主创造页（`monvhua:main_group`）。

| 类型 | 内容 |
| --- | --- |
| 魔法书（11 本） | `hiromagic:healing_magic`、`power_magic`、`apocalypse_magic`、`overload_magic`、`perception_magic`、`vision_magic`、`guard_magic`、`float_magic`、`liquid_magic`、`admin_magic`、`admin2_magic` |
| 物品 | `hiromagic:empty_cursed_bottle`、`label13_potion`、`ritual_sword` |
| 方块 | `hiromagic:gaze`、`plain_gaze`、`no_entry`（禁行方块，含区域保护） |
| 实体 | `overload_afterimage`、`flying_door`、`thrown_weapon`、`black_hole_orb`、`liquid_orb` |
| 状态效果 | `tredgim`、`blood_stained`、`deja_vu` |

主要标签门槛与原版一致：`Heal`、`Power`、`GrandWitch`、`Sandevistan`、`Perception`、`Vision`、`guard`、`Floating`、`LiquidControl`；管理员魔法书要求 OP 等级 ≥ 2，部分漂浮高阶能力还要求 `MonvhuaFull`。`Silenced`、`Healed`、`MonvhuaFull`、`monvhua` 计分板等与 monvhua 共用同一套语义。

---

## 6. 配置与数据

### 6.1 配置文件

配置使用 Gson pretty-print 保存，**绝大多数直接放在 `config/` 根目录**；`config/monvhua/` 下只有动作配置、文字区域播放计数与区域提示贴图。

| 文件 | 内容 |
| --- | --- |
| `config/clairvoyance_global.json` | 千里眼 7 阶段限制：每日次数、标记上限、标记过期、锚点上限、能量消耗／恢复 |
| `config/monvhua/actions.json`（+ `actions/`） | 动作定义、触发器与时间线 |
| `config/imitate.json` | 模仿：声波／静音／区域选择的解锁阈值 + 7 阶段参数 |
| `config/mirror.json` | 镜像 7 阶段：观看时长、成功率、视图数、半径、充能时间 |
| `config/mirror_display.json` | 镜像视口尺寸与扇区角度。**源码从未接入，属死配置** |
| `config/mirror_data.json` | 按玩家 UUID 保存的 2 个镜面槽位坐标与半径 |
| `config/gazeguidance.json` | 视线诱导：能量上限 + 7 阶段的消耗、恢复、半径、标记上限 |
| `config/gravity.json` | 重力：施加时长、伤害换算、表面移动消耗 + 8 组 7 阶段数值 |
| `config/through.json` | 穿墙：7 阶段的速度倍率与消失延迟（负值表示禁止） |
| `config/secret.json` | 隐秘／窃密 7 阶段的生效范围与概率 |
| `config/plant_magic.json` | 植物魔法：7 阶段的叶片速度、覆盖角、冷却 |
| `config/paint.json` | 绘画：画笔消耗倍率、油漆桶装填次数 |
| `config/dissolve.json` | 消散：速度与像素粒子寿命（其余参数硬编码） |
| `config/injured_bleeding.json` | 受伤出血：喷溅、粒子频率、血渍消退、蝴蝶概率等 |
| `config/area_tip.json` | 区域提示：区域组定义（形状、尺寸、消息、HUD 文本） |
| `config/monvhua/text_area_playback_counts.json` | 文字区域播放计数（键为 `玩家UUID:条目ID`） |
| `config/monvhua_body_pose_defaults.json` | 默认体型、默认姿态模式、世界预览默认模式 |
| `config/monvhua_carry_transform.json` | 公主抱／拖拽的姿势与视角偏移 |
| `config/monvhua_bubble_avatar_layout.json` | 活动气泡头像的位置、缩放与风格 |
| `config/monvhua_combined_config_screen.json` | 配置中心 UI 缩放（0.6–1.6） |
| `config/monvhua_ui_layouts.json` | 可拖拽界面布局（按命名空间保存） |
| `config/monvhua_command_panel.json` | 命令面板的页面、弹窗与预览配置（客户端侧文件） |
| `config/monvhua_playerlist_restrict.json` | 玩家列表限制开关 |
| `config/body_pose/body_pose_editor.json` | 姿态编辑器页面、预设与编辑状态 |
| `config/monvhua/textures/` | 区域提示与文字区域使用的自定义背景贴图 |

多数配置的修改流程是：客户端 C2S 上报 → 服务端校验（权限 2 或创造）→ 落盘 → 广播所有在线玩家。
少数子系统没有 JSON 配置：传送门用硬编码常量类，附身、牵手、秋千完全是运行时内存状态。

### 6.2 世界存档数据

以下状态随地图保存，换图或删档会丢失：

| 数据 | 载体 |
| --- | --- |
| 补魔法规则 | 存档内的 `data/monvhua_magic_refill.json`，首次保存时创建 |
| 区域提示 | PersistentState `monvhua_area_tips` |
| 箱子映射 | PersistentState `monvhua_chest_links` |
| 故障平面 | PersistentState `monvhua_glitch_planes`（按维度） |
| 传送门分组 | PersistentState `monvhua_portal_groups`（按维度） |
| 命令面板 | PersistentState `monvhua_command_panels` |
| 涂鸦覆盖 / 画纸数据 | PersistentState `monvhua_paint_overlays` / `monvhua_paint_papers` |
| 重力区域 | 存档根 JSON `monvhua_gravity_areas.json` |
| 热背包存档 | 存档根 JSON `monvhua_hot_backpack_save.json`（每玩家上限 48 条） |
| 画板 / 传送门 / 秋千 / 油漆桶 | 各自方块实体或实体自身的 NBT |

**不持久化**（重启即重置）：搬运、牵手、附身、千里眼标记与锚点、玩家故障、消散、植物魔法的叶片旅程、重力提取与持块群。

---

## 7. 兼容性与已知限制

### 兼容性

- **必须**安装 Modern UI，否则模组无法加载。
- GeckoLib 以本地 jar 参与编译，**未打包进产物**，也**未写入 `depends`**。
- **Sodium 事实上是客户端硬依赖**：传送门模块的 3 个 mixin 直接指向 Sodium 类（`ChunkBuilder`、`ChunkJobTyped`、
  `SodiumWorldRenderer`），既无 `@Pseudo` 也无插件门控，却列在必需的客户端 mixin 配置中；`fabric.mod.json` 未声明该依赖。
  未安装 Sodium 时是否崩溃**未经实测**。
- Iris／Axiom／EMF 的兼容 mixin 都在独立配置中由插件按 `isModLoaded` 门控，模组缺失时整体跳过。
- Distant Horizons 仅通过反射交互，无 mixin。

### 已知限制

1. **模组不会自动创建计分板**。`monvhua` 目标缺失时，该玩家的阶段逻辑被整体跳过。
2. **两套阶段编号容易混淆**：显示效果是 1–8，子系统配置是 1–7；第 8 阶段不参与数值配置。
3. **角色名单三处不一致**：`WitchRole` 14 个、模仿系统 15 个（多一个「典狱长」）、命令面板 23 个白名单。
4. **`en_us.json` 缺少 39 个键**（含全部 `sound.monvhua.*`、`command.monvhua.commandpanel.*` 与部分物品／方块名），
   英文环境会显示原始键名；另有 12 个骨架部件键只有英文。请以 `zh_cn.json` 为准。
5. **物品没有配方**，只能从创造模式物品栏获取。
6. **部分代码已停用**：`/placemannequin`（未注册）、画纸的贴回／保存逻辑（注释写明 temporarily disable）、
   `ThroughItem` 的隐身／失明／黑暗药水效果（三处均被注释，实际只做相位免碰撞）、`EyeAnimationHelper` 整文件、
   `StageConfigScreen` 整文件、`BackTextureRenderer`／`OrbitRenderer` 的调用，以及 `mirror_display.json`。
7. **4 个网络包永不注册**，`ModPackets` 是零引用的死类；`ExampleMixin`／`ExampleClientMixin` 模板仍在配置中启用。
8. **3 个 mixin 未登记进任何配置**，因此不会生效（`ServerPlayNetworkHandlerMixin`、`CarrierAttachedEntityRenderMixin`、
   `FirstPersonCarriedPlayerHeadHideMixin`）。
9. **客户端发包封装不统一**：约 82 处走 `SafeClientNetworking.send()`，另有约 100 处直接调用 `ClientPlayNetworking.send()`。
10. **画板**：方块实体渲染器的纹理按坐标常驻、永不回收（长时间游玩存在显存增长）；
    最大分辨率 1024×1536 时单次全量同步约 6 MB 且无分片，广播半径 128 格会成倍放大。
11. **消散配置共 28 个参数，其中仅 2 个可在 JSON 中配置**，其余 26 个硬编码。
12. **骨架身体部件的 `registerControllers()` 是空实现**，没有动画控制器。
13. 千里眼的超时退出默认被系统属性关闭；其提示文案与实际判定不一致。
14. **未完成的批次缺少超时清理**：区域提示的选区放置只在正常完成时移除，中途放弃会残留；类似的长生命周期静态集合还有多处。
15. 部分玩家可见文案存在编码损坏（乱码），已知出现在千里眼与相机观看模块。
16. **多个 C2S 包缺少权限校验**：`gazeguidance` 的 `UpdateConfigC2S`（可改全服视线诱导配置）、`gravity` 的
    `AdjustGravityC2S`／`SelectBlocksC2S`、`hot_backpack_save` 的 `RequestStateC2S`／`ApplySnapshotToSelfC2S`
    （可把他人存档套到自己身上）、传送门的 `deleteGroup`。
17. **模仿的解锁阈值只在客户端校验**，服务端仅检查冷却；区域模仿的坐标、半径与角色名服务端不校验。
18. `playerlist` 开关在登录时只补发 `true`、从不补发 `false`，客户端状态断线后不复位，可能出现跨服残留隐藏。
19. **镜像实际是单视口**（注释与命名描述的「双视口」没有实现），且每帧的世界渲染开销翻倍。
20. **画纸导入依赖 Windows 的 PowerShell + WinForms 文件选择器**，非 Windows 平台不可用且没有提示。
21. 传送门为**单向穿越且不跨维度**；秋千的 `remove` 不还原方块；附身不接管目标血量。
22. 受伤出血的致命一击看不到血；画板超过 65536 像素差异时整幅撤销历史被静默丢弃。

---

## 8. 开发指南

### 8.1 源码结构

项目使用 Minecraft 1.21.8 的 Mojang 官方映射和 Loom 的 `splitEnvironmentSourceSets()`，分为 `main`（通用与服务端）与 `client` 两个源集。发布 jar 通过 `remapJar` 转为 Fabric 的运行命名空间。

```text
src/main/java/com/kuilunfuzhe/monvhua/
  MonvhuaMod.java    入口：按顺序装配注册、网络、命令和各功能
  features/witchcraft/  角色、阶段、计分板和显示效果
  features/daynight/    昼夜规则、持久化、协议和服务端钩子
  features/{portal,gravity,paint,bodypose,forensics}/network/  各功能协议
  command/  config/  effect/  entity/  event/  features/  item/
  mixin/    network/  screen/  sound/  util/

src/client/java/com/kuilunfuzhe/monvhua/
  MonvhuaModClient.java   客户端入口：渲染、GUI、HUD、按键与网络接收
  features/bodypose/    编辑界面、视口和姿态预览渲染
  features/daynight/    昼夜设置、客户端状态与世界时钟钩子
  client/  compat/  event/  fantasy/  features/  gui/  mixin/
  model/   network/  register/  renderer/  util/

src/test/java/.../features/   法证、区域提示、昼夜、秋千和搬运等回归测试
```

### 8.2 构建与运行

```bash
./gradlew build -Pkl1FixedVersion  # 完整构建 → build/libs/，保留当前版本号
./gradlew compileJava      # 仅编译通用／服务端源集
./gradlew runClient        # 启动测试客户端
./gradlew runServer        # 启动测试服务端
./gradlew test             # JUnit 测试
```

- Gradle wrapper 9.4.1（`distributionUrl` 指向阿里云镜像）；Loom 声明 `1.16-SNAPSHOT`。
- 可选编译依赖 Better Command Block UI 默认从 `run/mods/bettercommandblockui-0.5.3-1.21.7.jar` 读取，
  该路径不存在时用 `-PbetterCommandBlockUiJar=<路径>` 指定，否则客户端源集无法编译。
- GeckoLib 由 `libs/` 内的本地 jar 提供。

### 8.3 版本号会自动自增

`build.gradle` 在**配置阶段**就会改写 `gradle.properties`：命令行任务的最后一段名称属于
`build`／`assemble`／`jar`／`remapJar` 时，把 `mod_version` 的 **patch 位 +1**（后缀保留），并**写回文件**。
一次 Gradle 调用只自增一次；构建失败时也已经被改掉。因此构建后 `gradle.properties` 必然产生未提交改动，
执行构建时传 `-Pkl1FixedVersion` 可使用当前声明版本并跳过写回。

### 8.4 网络包与 Mixin

所有数据包使用 Fabric `CustomPayload` + `PayloadTypeRegistry`，主体为 `record + static Id + PacketCodec` 模式，
ID 形如 `monvhua:<snake_case>`。

- 共 **263 个 `CustomPayload`**（S2C 122、C2S 140、双向 1），其中 `network/` 包下 254 个，
  另有 9 个由附身子系统自行注册，不经过统一入口。
- 注册入口为 `network/ModNetworking.java` 的 `registerS2CPackets()`／`registerC2SPackets()`，两端各调用一次，
  由每个包内的静态标志保证幂等；此外 `MonvhuaMod` 内直接注册约 60 个包，部分子系统也自行注册。
  所以「全部经 `ModNetworking` 注册」并不成立。
- 客户端发包封装 `SafeClientNetworking.send()` 会做 `canSend` 检查并捕获异常，但并非所有调用点都使用它。

Mixin 共 **5 个配置**：

| 配置 | 环境 | 条目 | required | 说明 |
| --- | --- | --- | --- | --- |
| `monvhua.mixins.json` | 双端 | 39 | true | 重力、倒置区域、传送门、附身、聊天改写、秋千碰撞等 |
| `monvhua.client.mixins.json` | 客户端 | 74 | true | 搬运抱姿、相机、镜像、反转渲染、Sodium 兼容、附身输入等 |
| `monvhua.axiom_compat.mixins.json` | 客户端 | 6 | false | Axiom 兼容，插件按 `isModLoaded("axiom")` 判定 |
| `monvhua.iris_compat.mixins.json` | 客户端 | 2 | false | Iris 镜像管线与传送门着色器 |
| `monvhua.emf_compat.mixins.json` | 客户端 | 3 | false | EMF 抱姿动画兼容 |

### 8.5 测试与 CI

单元测试用 `./gradlew test`，目前只覆盖秋千几何。仓库里的 `.github/workflows/build.yml` 会执行 `./gradlew build`，
但 `.github/` 被 `.gitignore` 忽略且未提交，因此**当前不会实际运行**。

---

## 9. 资源与本地化

- 状态效果图标：`assets/monvhua/textures/mob_effect/<role>_<stage>.png`；内置皮肤：`textures/local_skin/`；
  构建直接使用仓库中现有的模组图标。
- 语言文件：`assets/monvhua/lang/{zh_cn,en_us}.json`。**以 `zh_cn.json` 为准**，`en_us.json` 缺 39 个键
  且另有 12 个骨架部件键为英文独有。
- 部分玩家可见文案硬编码在 Java 中（画板界面、传送门编辑器、服务端提示等），存在中英混排与编码损坏；
  秋千组装棒在两个语言文件里都没有名称。

---

## 10. 许可

本项目使用 [GNU General Public License v3.0](LICENSE)。作者：kuilunfuzhe、shushuwonie。


## 遗体整体倍率适配（2026-11-14）

主项目已接入 SimplePhysics 的标准/细手臂整体倍率接口，支持 0.5–2.0。死亡时的 corpse_scale 快照用于实时物理、静态姿态、模型和伤口显示、交互拾取、物理抓取及拖拽端点；线索预览使用同一组表面变换。新增带倍率的姿态存档 version 4，旧 version 1/2/3 仍按 1.0 读取。超范围体型保留静态遗体。

服务器需使用支持 `RagdollDefinition.standard(float)` / `slim(float)` 的新版物理前置，客户端与服务器需更新主模组。内部物理桥 API 已升至 9。编译及相关 11 项 JVM 测试通过，实际游戏/服务器启动、Linux 原生运行和发行打包交由手动验证。详见 [第一阶段实施记录](md/遗体整体倍率第一阶段主项目实施记录.md)。


## 遗体肢体独立分离（第二阶段，2026-11-14）

已接入 simple 的规范身体子集与帧边界运动移交。管理员可用 `/mvcorpse physics detach <target> head|left_arm|right_arm|left_leg|right_leg` 单独分离部位；`/mvcorpse physics topology <target>` 查看结构。支持连续分离到仅剩躯干，继承整体 scale、皮肤、绘画、伤口与速度；离体件用物理抓取器移动。原背包保留在残余身体。冻结、抓取、搬运和时间轴操作期间拒绝分离。

客户端/服务器主模组与服务器 simple 前置需同步更新，内部桥 API 为 10，子集姿态存档 version 5 兼容读取旧版。实际启动及发行打包交由手动验证。各独立对象目前只与地形碰撞，不互相碰撞。命令、恢复边界和验收步骤见 [第二阶段实施记录](md/遗体肢体分离第二阶段实施记录.md)。


## 武器跳劈断肢与空中冻结调姿（2026-11-14）

默认斧类通过物品标签 `monvhua:forensics/can_dismember` 获得断肢资格，数据包可扩展。普通玩家对稳定遗体的颈部、肩部或髋部进行两次下落期跳劈（攻击冷却至少 90%）：第一次提示连接处受损，第二次成功提交后提示该部位已断开；每次有效命中立即在实际命中点显示血色粒子，地面血迹遵守原有有限血量。各连接处的第一次损伤独立存档，失败可重试。

物理抓取器全身冻结后，可切单肢体模式并右键其他部位继续调姿；先确认全部刚体固定再恢复局部动态，其他部位保持空中位置。桥 API 仍为 10，本轮 simple 只新增原生回归验证。38 项相关 JVM 测试和标准/细手臂原生抓取回归通过；启动及发行打包仍交由手动验证。详见 [本轮实施记录](md/遗体跳劈断肢与空中冻结控制实施记录.md)。


## 空中固定交互修正与肢体空手拾起（2026-11-14）

物理抓取器首次右键静态遗体时，从保存的姿态直接接管。默认抓躯干使用全身动态，抓四肢或头部使用局部动态。抓取中按 V 在局部和全身动态之间切换，抓取点保持在同一部位。按 F 在空中固定并松开，随后可以右键其他肢体继续调姿。空闲时对准已固定遗体按 F 可恢复全身物理。

独立头部和四肢的探查轮盘上方新增“拾起”：双手空闲拿在身前，保持原生物理和地形碰撞，轮盘“放下”后自由落地。需要离体件已稳定；重新载入的静态部位首次选择先接入物理。42 项 JVM 测试及标准/细手臂、0.5–2.0 倍率的原生固定/拾起回归通过。详见 [修正记录](md/遗体空中固定与肢体物理拾起修正.md)。启动和发行打包仍由手动验证。


## 武器 tag 多类型补充与后续方案（2026-11-15）

武器能力标签支持 cut、puncture、blunt、burn、other；没有匹配独立 profile 时，单 tag 近战直接分类，多 tag 使用现有攻击模式按键选择本次伤害类型，未选择则保持不明确。既有 sword/axe 等 profile 优先；can_dismember 仍只表示断肢资格。主/客户端编译及 20 项针对性测试通过。配置示例见 [武器标签实施说明](md/武器物品标签伤害类型与多模式实施说明.md)。

已只读核查本地 kom_dying 1.2.2 jar，按用户确认先比较“隐藏玩家＋物理代理”和“真实玩家模型物理化”，未修改濒死行为或第三方 jar，详见 [两路线比较](md/kom_dying濒死物理化兼容两路线比较方案.md)。最后阶段 [遗体消散编辑方案](md/遗体消散最后阶段编辑方案.md) 已给出任务、分离件家族、材质粒子、状态交接与清理路线，尚未实装。未执行游戏启动或发行打包。


### kom_dying 1.2.2 可选濒死代理

带 `dead_body`（不同时带 `dead_part`）的玩家进入 kom_dying 初始濒死阶段时，复用服务端六部位物理会话显示独立代理；收到可用帧后客户端隐藏真实玩家。空主手对准代理右键转交原模组救援，保留其权限、距离、进度和移动取消规则。代理不提供尸检/断肢/背包，不提前转移物品或生成正式遗体。救援成功恢复玩家；取消击杀进入移动倒计时立即撤掉代理；初始阶段真正死亡则将现有会话交给唯一正式遗体，避免二次倒地。

仅门控支持 kom_dying **1.2.2**，无硬依赖；沿用标准/细手臂与均匀 scale 0.5–2.0、正常重力和现有物理后端范围。故障、超容量、换维度或尺度改变时回退原显示；濒死/倒计时中直接退出或切观察者时，先结算唯一正式遗体再清理代理，普通退出与救援成功不触发此结算。代理与持续遗体共享驻留容量，`/mvcorpse physics status` 显示 `downed` 数量。未修改/分发第三方 jar；目标模组自身要求 Loader >=0.18.3。详细实现和双端手动验证见 `md/kom_dying隐藏玩家物理代理实施说明.md`（md 为本地方案目录）。


## 线索系统 tag 与清场用法

这里的实体 tag 使用 `/tag` 和 `@e[tag=...]`；物品标签则由数据包定义，两者不能混用。

| 实体 tag | 对象与用法 |
| --- | --- |
| `dead_body` | 加在玩家上，死亡生成完整遗体并启用法证记录：`/tag @a add dead_body` |
| `dead_part` | 加在玩家上，死亡生成肢体；与 dead_body 同时存在时优先肢体模式 |
| `monvhua:no_corpse_drag` | 加在玩家上，禁止拖拽遗体；移除后恢复 |
| `monvhua_corpse` | 自动加在遗体、肢体的模型和交互实体上，供统一选择和清除 |
| `monvhua_corpse_body` | 自动标记完整遗体或仍包含躯干的物理遗体，以及对应交互实体 |
| `monvhua_corpse_limb` | 自动标记独立肢体，以及对应交互实体 |
| `monvhua_corpse_visual` | 自动标记上述模型实体（item_display） |
| `monvhua_corpse_interaction` | 自动标记上述交互实体（interaction） |
| `monvhua_corpse_display:<UUID>` | 内部关联标签，位于交互实体；用于重载后恢复模型配对，不需手动添加 |
| `monvhua_physics_test` | 管理员物理测试载体标记，由测试指令生成 |
| `monvhua_split_candidate` | 内部断肢事务临时载体标记，提交成功后移除，不需手动管理 |
| `monvhua_downed_proxy` | Kom 倒地兼容代理的内部标记，不等于玩家已经死亡 |

遗体清除标签会在生成时添加，已加载的旧遗体配对会自动补齐。掉落的背包物品不包含在这些实体标签中。清场只删除场景载体，不删除案件卷宗、卡片和伤情历史。

管理员可使用以下正式清场指令（权限等级 2，无需开发开关，固定参数支持补全）：

| 指令 | 作用 |
| --- | --- |
| `/mvcorpse cleanup world preview` / `confirm` | 预览或清除当前执行维度已加载的遗体、肢体和配套交互实体 |
| `/mvcorpse cleanup near <radius> preview` / `confirm` | 以执行位置为球心清除，半径 0–2048 格；按模型原点距离选择，配对交互实体一并清除 |
| `/mvcorpse cleanup all preview` / `confirm` | 预览或清除服务器所有维度已加载的遗体与肢体 |

兼容添加清除标签前的旧遗体：识别本模组部位物品、`monvhua:combined_body` 模型、线索载体绑定及旧关联记录。识别出的编辑器身体也属于清除对象；普通展示实体、玩家、活人倒地代理和掉落物不属于清除对象。带内部关联标签/映射或遗体清除标签的孤立交互实体也会清理。正在分离肢体的载体及其交互实体跳过并报告，可待分离结束后再次执行。

`preview` 不修改世界；`confirm` 按执行时重新扫描的结果立即清除，**遗体背包随载体删除，不掉落物品**。清理会关闭相关背包界面、取消物理抓取与搬运、清除搬运恢复状态并注销当前载体，保留案件、卡片、已收集线索及血迹。只扫描已加载实体，不强制加载区块；未加载区域的旧遗体需加载后再次清除。只有旧式隐藏盔甲架、无法识别的第三方模型或已丢失全部关联与标签的普通 interaction 不会猜测删除。

命令方块可直接使用；例如 `/execute positioned 100 64 100 run mvcorpse cleanup near 16 preview`，或 `/execute in minecraft:the_nether run mvcorpse cleanup world confirm`。这些指令与原有开发用 `/mvcorpse clear <target>`（清除姿态）不是同一功能。

本批清场代码与识别规则用例已加入，静态差异检查通过；编译及运行验证待执行。

```mcfunction
# 清除当前维度所有已加载遗体及肢体，包含透明交互实体
/kill @e[tag=monvhua_corpse]
# 只清除独立肢体及其交互实体
/kill @e[tag=monvhua_corpse_limb]
# 以执行位置为中心清除附近载体（distance 为实体原点距离）
/kill @e[tag=monvhua_corpse,distance=..16]
# 玩家自身或命令方块所在位置，半径 16 格的血迹区域
/monvhua-blood clear near 16 preview
/monvhua-blood clear near 16 confirm
# 命令方块按每名玩家的位置清除
/execute as @a at @s run monvhua-blood clear near 16 confirm
# 指定坐标为中心（保持原有两角点清除语法可用）
/execute positioned 100 64 100 run monvhua-blood clear near 16 confirm
```

血迹为存档补丁，不是实体，不能用 `/kill` 清除。near 的半径按中心方块的 X/Y/Z 三轴扩展；0 表示仅当前方块。仅作用于指令执行维度。原有 `clear <from> <to> preview|confirm` 也支持 `~` 相对坐标。

| 物品注册表标签 | 用途 |
| --- | --- |
| `monvhua:forensics/can_cut` | 切割能力 |
| `monvhua:forensics/can_puncture` | 穿刺能力 |
| `monvhua:forensics/can_blunt` | 钝击能力 |
| `monvhua:forensics/can_burn` | 烧灼能力 |
| `monvhua:forensics/can_other` | 其他伤害能力 |
| `monvhua:forensics/can_dismember` | 允许武器触发断肢，默认包含斧类；不单独指定伤害类型 |
| `monvhua:prevents_corpse_drag` | 主手或副手持有该标签物品时限制探查轮盘的拖拽入口 |

物品标签示例：在数据包 `data/monvhua/tags/item/forensics/can_puncture.json` 写入 `{"replace":false,"values":["minecraft:stick"]}`，执行 `/reload`。该配置按物品种类生效。多个伤害能力表示可选攻击模式，需绑定并使用切换攻击模式按键；独立武器 profile 优先。自定义 profile 的 `match.tag` 还可引用任意自定义物品标签，详见 [武器标签实施说明](md/武器物品标签伤害类型与多模式实施说明.md)。

身体生成还支持以本地皮肤名称作为玩家 tag 选择皮肤（属于外观选项）：`anan`、`coco`、`ema`、`hanna`、`hiro`、`mago`、`miria`、`mll`、`nnk`、`noa`、`reiya`、`sherry`、`suinaixiang`、`yalisa`、`yuki`、`kanshou`。例如 `/tag @s add ema`；只保留一个皮肤名称 tag，避免多选不确定。当前未实现“添加某个玩家 tag 即可查看更多深层线索”的权限入口，不应把这一后续设想作为现有功能使用。`monvhua:corpse`、`corpse_pose`、`corpse_wounds`、`monvhua:forensics.selected_mode` 等是物品数据字段，不是 `/tag` 实体标签。


### `master` 时间信息差

实体 tag `master` 是线索查看权限标签。带有该 tag 的玩家在直接探查遗体、打开个人线索界面、比较板和世界线索面板中，可看到记录保存时的精确案件时间；没有该 tag 的玩家继续只看到原有“大致时间”。

```mcfunction
/tag <玩家> add master
/tag <玩家> remove master
```

时间读取自数据包记分板：`GlobalTime TimeRun` 与 `GlobalTime Days`。当前数据包约定 `TimeRun` 每 30 点为一分钟，`0` 点对应 06:00，显示格式为 `第N天 HH:MM`。死亡时保存 `death_time`，每次伤害记录保存 `event_time`；因此 master 可以同时看到“伤口发生时间”和“玩家死亡时间”。

该时间是事件发生时的快照，读取线索时不会用当前时间倒推旧记录。若创建记录时数据包未提供 `TimeRun` 或 `Days`，该记录不会显示精确时间。旧存档缺少这两个字段时也保持原有大致时间，避免伪造精确结论。`master` 只影响展示权限，不改变伤害、死亡或线索收录逻辑。


### 断线遗体生成修正与多实体优化路线（2026-11-23）

正常退出、踢出、重启、倒地退出及切旁观均不再补生成遗体；实际死亡继续生成。断线仅在服务端线程清理倒地临时代理。日志中的 C2ME `Async entity load` 对应错误线程生成实体，已移除此调用路径。多实体优化列为后续优先工作，含日志已安装优化模组的兼容矩阵，见 [多实体性能优化与兼容阶段计划](md/多实体性能优化与兼容阶段计划.md)。

### 遗体性能采样与首批优化（2026-11-23）

已加载遗体使用生命周期索引维护，不再每 tick 跨所有维度查找整张遗体表。静止遗体复用碰撞几何，位移仍同步交互实体；姿态、倍率、旋转、数据或交互实体变化时重新计算。遗体背包每秒检查内容快照，仅变化时编码；检查包含数量和全部组件，卸载和停服仍执行最终保存。缓存不改变证据内容，也不减少伤口或血迹。

以下指令需要管理员权限等级 2，支持聊天栏或控制台；所有参数都是固定可补全选项。

| 指令 | 作用 |
| --- | --- |
| `/mvcorpse physics performance start` | 清空旧采样并开始统计 |
| `/mvcorpse physics performance report` | 查看各模块耗时、缓存命中/重算次数，以及已加载载体、关联和背包数量、维度分布 |
| `/mvcorpse physics performance stop` | 停止采样并输出报告，保留结果 |
| `/mvcorpse physics performance reset` | 关闭采样并清空结果，不删除遗体或线索 |
| `/mvcorpse physics performance mods` | 查看实际运行时加载的性能与兼容相关模组内部版本 |

采样默认关闭，不持续写日志。各模块保留最近 512 次调用的 p50/p95/p99/max，并记录本轮累计调用数、累计耗时和缓存次数；这些是本模组服务端耗时，不是全服 MSPT、客户端帧时间或网络字节。`MAINTENANCE` 包含 `GEOMETRY` 和 `INVENTORY`，请勿直接相加。采样流程、当前模组重复项及未完成的实测见上述阶段计划。

### 遗体休眠与同步优化（第三阶段首批）

本批代码已接入，编译/回归测试待执行。空闲遗体和倒地代理在休眠、支撑静止或固定状态不再持续推进物理时钟；地形检查保持原有轮询，抓取、搬运、控制和地形变化仍可恢复模拟。休眠期间不重复生成相同姿态的历史帧，物理历史按实际模拟时钟记录，案件伤害/死亡时间继续使用原有时间来源。

同一轮网络同步中，每个载体只组装一次公开姿态，仍按每名玩家的维度、实体跟踪和 64 格距离筛选；每份完整快照最多 24 个载体。相同快照省略重复发送，并在约 0.5 秒后的下一次同步检查发送保活包；内容变化在下一轮检查发送。离开范围、跨维度、释放抓取和关闭时间轴同样参与变化判断；新连接或重生重新发送完整状态。没有改为增量包，客户端仍按完整列表清理已离开视野的载体。服务端与客户端建议同步更新，以正确显示新增的休眠最终帧状态。

使用原有 `performance start/report/stop` 即可额外观察以下计数：

| 计数 | 作用 |
| --- | --- |
| `PHYSICS_ADVANCED` | 物理时钟推进请求次数（遗体及倒地代理） |
| `PHYSICS_IDLE_SKIPPED` | 静止状态省略推进的次数 |
| `NETWORK_VIEW_ENCODED` | 广播轮次中公开载体姿态组包次数，不随观察者人数重复 |
| `NETWORK_PACKET_SENT` | 完整姿态快照发送次数，含保活 |
| `NETWORK_PACKET_SKIPPED` | 内容未变且未到保活时间而省略发送的次数 |

上述计数不代表网络字节、原生求解步数或 TPS 提升。严格网络字节预算、逐载体增量同步及客户端多面板渲染预算仍待后续实施。

### 客户端优化与武器血迹补充规划（2026-11-25）

客户端首批代码减少了遗体查询/快照接收时对场景实体的重复遍历，并为动态遗体主世界绘制加入覆盖部位、倍率和插值运动的保守视锥检查；独立线索预览不使用主摄像机的剔除结果。代码及测试用例已加入，编译和实机验证待执行，详见[多实体性能优化与兼容阶段计划](md/多实体性能优化与兼容阶段计划.md)。

[武器血迹补充阶段计划](md/武器血迹补充阶段计划.md)已整理现有近战武器沾血基础，按可靠沉积与尸后接触、检查收录分享、清洗与二次转移、模型外观四批推进；说明 master 时间信息差、混淆线索和旧数据兼容。本轮只编写武器方案，未实装这些补充功能。
# 2026-11-25 实施补记：武器残留数据基础

武器血迹 W1a 已接入服务端残留存储：新增干燥后仍保留的有界来源摘要、状态版本及 v1→v2 迁移。旧残留历史不足时标记未知；部分清洗减量后来源降为未知，洗净后清空。原湿血转移规则保留。本批不增加武器检查 UI、清洗动作或染血外观。

主端/客户端编译和 forensics 回归通过，177 项测试零失败；游戏内兼容与性能验收仍待执行。Sonnet 规划使用用户授权的 `claude-sonnet-5` 完成；Terra 验收因 `gpt-5.6-terra` 提供方返回 404 未执行。

升级前备份残留存档；v2 写回后不能只换回旧 jar，回退需同时恢复相应备份。详情见 [阶段实施清单](md/阶段复审与细化实施清单.md)。

## 武器接触与清洗接口补充

新增尸后有效伤口的有限预算武器染血；生前和尸后统一沉积入口。伤口渲染增加有界纯像素采样缓存，保持原图案与姿态。

以下管理指令需要权限等级 2，强度为 0–1，均支持目标选择器；`preview` 为预览，`apply` 为提交：

```mcfunction
/mvforensics clean weapon <targets> <mainhand|offhand> <strength> <preview|apply>
/mvforensics clean body <targets> <all|hands|torso|left_sole|right_sole> <strength> <preview|apply>
```

武器目标为在线存活玩家；身体目标也可为已加载的有效遗体 item_display。例：`/mvforensics clean weapon @s mainhand 1 apply`。

其他模组可调用 `ForensicCleaningApi.cleanWeapon/previewWeapon`；身体复用已有的 `cleanBody/previewBody`。API v2 支持服务器线程校验、动作去重和处理预算，不自动扣水；调用方负责权限、距离和资源检查。完整 Java 示例、参数、返回结果和限制见 [清洗接口接入说明](md/清洗接口与武器血迹接入说明.md)。

本批 main/client 编译和 forensics 187 项回归通过；尚未完成游戏内完整交互与性能采样。`claude-sonnet-5-5` 已参与规划；指定 `gpt-6-luna` 验收调用因提供方 404 未执行。

## 物理遗体外层与血蝴蝶方案

物理遗体和持久刚体姿态已接入普通遗体同用的 3D 皮肤体素外层，涵盖帽、上下躯干、袖和裤层；仍需游戏内确认 default/slim、运动/静止接管、断肢和预览显示。外部模型不因此自动适配。

[血蝴蝶方案](md/血蝴蝶寻路与遗体外层修复方案.md)保留算法比较，当前实际行为与配置见[血蝴蝶实现与配置说明](md/血蝴蝶实现与配置说明.md)。

只有遗体/肢体形成的较大血泊会每 200 服务端 tick（通常 10 秒）生成一批。每个地点为 100 格内存活、非旁观、非倒地玩家各生成一只（Carpet 假人计入），并锁定各自目标。单只寿命独立随机 100–416 tick，即 5–20.8 秒；抵达后持续环绕玩家，同一目标已有到达者时，追踪中的蝴蝶提高 10% 速度，不叠乘。

运动层与 A* 搜索分开，路径节点同 tick 消费，使用安全曲线转向和局部试探，保留原生粒子限幅随机漂移。客户端轨迹逐 tick 播放，不再重复包尾位置。每步都检查方块碰撞和已加载区域，不强制加载区块。

自然到期后，在 4 格内检查最近的最多 32 个可绘制完整方块面，留下小型匿名血迹；残留不再生成蝴蝶。默认单维度/全服上限 48/128、每 tick 最多尝试出生 4 只、每周期最多 128 个来源地点仍有效，上限可能减少生成量。旧配置 `lifetimeTicks`、`sourceCooldownTicks`、`targetRadius` 保留兼容，但不驱动当前寿命范围、周期和目标半径；客户端与服务端需同时更新至 `blood_butterflies_v2`。

## Carpet 假人击杀与断线（2026-11-26）

Carpet 假人的 `/kill <目标>` 会直接移除假人，绕过正常死亡事件；现已为这个入口补齐遗体生成。仍需 `dead_body` 或 `dead_part` 标签，同一条生命只生成一次；普通伤害死亡沿用原死亡事件。`/player <名字> kill` 属于管理移除，不作为死亡生成遗体。真人断线、踢出和服务器停止不补生成遗体。

main/client 编译及 195 项 forensics 回归通过。隔离世界使用实际 Carpet 1.4.177 验证了 `/kill`、伤害死亡、重复击杀、管理移除、未标记假人、真人零血断线、关闭线索系统时的去重以及延迟断线处理。复测入口：`runClient -PcarpetDeathGameTest=true -PphysicsPreviewRunDir=build/carpet-death-smoke`，需该目录的 `mods` 中有 Carpet；结果为 `build/carpet-death-smoke/carpet-death-pass.txt`。此修复未改动断线补生成规则。

未安装 Carpet 的隔离客户端也已启动并完成血蝴蝶检查。Sonnet 完成规划，Luna 合并三次材料后审查通过；本轮实机覆盖开发映射环境，尚未执行发行包环境或其他 Carpet 版本的集成验收。

## IDEA 开发启动重映射保护（2026-11-26）

开发启动改由 `com.kuilunfuzhe.monvhua.dev.StableDevLauncher` 转交原 Dev Launch Injector。它在调用原入口前用共享 URI 打开工作目录 `mods` 根目录的 JAR，并在原入口返回后释放自己创建的文件系统，避免 Fabric Loader 0.19.2 / TinyRemapper 异步归还输入文件时，另一线程仍复制资源而出现 `ClosedFileSystemException`。仅开发启动启用，发行版的模组入口不变；保持原模组文件、版本和存档。

Gradle 的 `runClient`、`runServer` 及 Loom 生成的 IDEA 启动入口统一配置。已有 IDEA 的 Minecraft Client / Server 配置也已同步；若 IDE 尚显示旧入口，请重新加载 Gradle 项目，确认主类为上述 `StableDevLauncher`，其余 `fabric.dli.*` 参数沿用原值。

本轮使用当前 `run/mods` 完整环境实际启动，输出 `Holding 30 mod archives open`，Loader 加载 139 个模组并完成客户端纹理、面板、ETF 等资源初始化，未再出现重映射失败。197 项 forensics 回归通过，含两个实际调用 Loader 内置 `FileSystemReference` 的文件生命周期测试。未把这次启动验收等同于所有第三方模组游戏功能验收。

运行期间请退出游戏后再更换 `mods` 中的文件，开发入口会保持这些输入文件打开。保护针对根目录 JAR；不同 Loader 版本、额外扫描目录和其他启动器的开发环境仍需单独验证。Axiom 原文件已还原 `run/mods/Axiom-5.4.2-for-MC1.21.8.jar`，未使用临时预映射依赖方案。
