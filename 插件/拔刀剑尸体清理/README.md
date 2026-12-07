# 拔刀剑尸体清理 · SlashBladeCleaner

> 自动清理拔刀剑（SlashBlade 1.12.2）死亡掉落生成的“刀挂台尸体”，防止长期堆积卡服。
> 一个 jar，服务端插件，不需要改模组配置。

生成物：`SlashBladeCleaner-1.0.0.jar`（Java 8 字节码，适用于 CatServer / Mohist / 1.12.2 Bukkit 混合端）

---

## 一、“尸体”到底是什么

扒过 `SlashBlade-mc1.12-r33.jar` 的字节码，结论很明确：

1. 玩家/怪物死亡时，掉落的刀会被打上 `SB.DeathDrop` 标记
   （`mods.flammpfeil.slashblade.event.PlayerDropsEventHandler`）。
2. `ItemSlashBlade#onEntityItemUpdate` 发现这个标记后，会把地上的刀实体替换成
   `mods.flammpfeil.slashblade.entity.EntityBladeStand`（就是“插在地上的一把刀”）。
   受 `config/flammpfeil.slashblade.cfg` 里 `general { SafeDrop = true }` 控制，默认开启。
3. 怪物掉落同理（`general { MobSafeDrop = true }`，`IsNoStandDrop` 标记可跳过）。
4. **这个实体没有任何寿命**，不刷怪上限、不会自然消失，
   只有玩家亲手打掉才会没。所以开服久了，主城、刷怪点、死亡点会堆满这种“尸体”。

插件就是定时把到期的尸体删掉——**删之前先把里面那把刀掉出来还给你**。

## 二、插件做了什么

- 定时扫描世界里的 `EntityBladeStand`（可配置成别的实体类）。
- 用**首次发现时间**算寿命（写在 `stands.dat` 里），重启服务器不会重新计时。
- 到期后：先把刀从尸体里取出来扔在地上（并打上 `noBladeStand` 标记，
  防止被拔刀剑又变回尸体），再删除尸体。
- 只清理**死亡掉落**产生的尸体；玩家自己摆放的刀挂台默认不动。
  判定方式：尸体出现的位置/时间与最近的玩家或怪物死亡点匹配（默认 15 秒、4 格）。
- 支持世界里白/黑名单、单次清理上限、附近玩家提示、统计与手动命令。

## 三、安装

1. 把 `SlashBladeCleaner-1.0.0.jar` 丢进服务端 `plugins/`。
2. 重启服务器（首次启动会生成 `plugins/SlashBladeCleaner/config.yml`）。
3. 看一眼控制台有没有：
   ```
   [SlashBladeCleaner] 已启用：间隔 100 tick，寿命 900 秒，目标 [...]，仅清理死亡尸体=true
   ```
4. 想改配置就改 `config.yml`，然后 `/sbclean reload`（不用重启）。

## 四、配置说明（plugins/SlashBladeCleaner/config.yml）

| 配置项 | 默认 | 说明 |
| --- | --- | --- |
| `check-interval-ticks` | 100 | 多久扫一次，20 tick = 1 秒 |
| `max-remove-per-check` | 30 | 单次最多删几具，防卡顿 |
| `remove-after-seconds` | 900 | 尸体存在多少秒后清理 |
| `only-death-drops` | true | 只清死亡尸体；改成 false 则玩家摆的刀挂台也按寿命清 |
| `drop-blade` | true | 清理前把刀掉出来（强烈建议保持 true） |
| `force-remove-without-drop` | false | 取不出刀时是否仍然删除；默认安全优先，保留并报警 |
| `dropped-blade-despawn-seconds` | 0 | 掉出来的刀多久后消失，0 = 原版默认（约 5 分钟） |
| `worlds` / `world-blacklist` | 空 | 世界白名单/黑名单 |
| `death-match-seconds` / `death-match-radius` | 15 / 4.0 | 判定“死亡尸体”的时间窗与半径 |
| `notify-radius` / `notify-message` | 8.0 / … | 清理时提示附近玩家 |
| `entity-classes` | `EntityBladeStand` | 要清理的实体类名，支持 `*` 通配符和简名 |
| `debug` | false | 打印判定细节（配尸体时很有用） |

## 五、命令

| 命令 | 说明 |
| --- | --- |
| `/sbclean info` | 看当前配置、已登记尸体数、上次扫描结果 |
| `/sbclean run [半径]` | 立刻扫描一次（不带半径 = 全服） |
| `/sbclean list [半径]` | 列出附近的尸体及寿命/是否有刀 |
| `/sbclean test [半径]` | **预演**：只报告会清理什么，不动手 |
| `/sbclean adopt [半径]` | 把附近已经存在的尸体登记为死亡尸体（用于插件上线前就堆着的老尸体） |
| `/sbclean debug [半径]` | 打印实体类名，写配置时用来抄类名 |
| `/sbclean reload` | 重载配置 |

别名：`/bdc`、`/bladeclean`、`/qingli`。权限：`sbclean.admin`（默认 OP）。

## 六、安全设计

1. **默认不动玩家摆放的刀挂台**（`only-death-drops: true`），只清死亡掉落物。
2. **先掉刀再删实体**，玩家的刀不会凭空消失。
3. 掉出来的刀会带 `noBladeStand` 标记，不会被拔刀剑重新变回尸体（否则会“越清越多”）。
4. 取不出刀（反射失败/模组版本不同）时**保留尸体并打印警告**，不会硬删。
5. 寿命用 `stands.dat` 记录首次出现时间，重启、区块卸载都不会“重新计时”。
6. 单次清理有上限，且全部在主线程按 tick 分批进行。

## 七、上线后建议

- 先 `/sbclean test 64` 看看判定结果，确认无误再等自动清理。
- 地上已经堆了一大片老尸体：`/sbclean adopt 128` 一次性登记，之后按寿命自动清掉。
- 想立刻清空某片区域：`/sbclean run 64`。
- 如果服务器上还有别的模组也留实体（例如拔刀剑的幻影剑），用 `/sbclean debug` 抄类名加到 `entity-classes`。

## 八、重新编译

```powershell
.\build.ps1
```

需要 JDK 8（`C:\Users\Administrator\.jdks\temurin-8`）和 `lib\CatServer.jar`（提供 1.12.2 Bukkit API）。
