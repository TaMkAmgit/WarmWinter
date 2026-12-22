# WarmWinter

**Snow instead of rain, and campfires that push the winter back when you feed them coal.**

A small Paper plugin that gives your server a New Year mood. [Русская версия ниже](#русский).

![Village under snow](docs/village.png)

## Features

- It snows everywhere it used to rain, and the snow piles up on the ground.
- Torches and campfires melt snow just like in vanilla.
- Feed coal to a campfire and it thaws the snow further and further around it.
- Purely server-side: players join with a vanilla client.
- Your worlds are safe: biomes are not rewritten. Remove the plugin and it rains again.

| Before | With coal |
| --- | --- |
| ![Before](docs/before.png) | ![After](docs/after.png) |

## Feeding a campfire

- **Right-click** a lit campfire with coal, or simply **throw** the coal in.
- **Shift + right-click** adds the whole stack at once.
- Coal, charcoal and coal blocks (worth 9) all work.
- The radius is 4 blocks plus 1 per coal, up to 24.
- One coal burns for 2 minutes, and the warm zone shrinks as the coal burns away. Coal survives restarts.
- Right-click with an **empty hand** to see the radius, the time left and a ring of flames along the edge.

![Ring of flames](docs/ring.png)

## Installation

1. Requires **Paper 26.2** and Java 25.
2. Put the jar into `plugins`.
3. Restart the server. `/reload` is not enough, because biomes only load at startup.

Try it with `/weather rain`.

## Configuration

`plugins/WarmWinter/config.yml`, applied after a restart:

| Option | Default | What it does |
| --- | --- | --- |
| `snow.enabled` | `true` | Snow instead of rain |
| `snow.in-dry-biomes` | `false` | Also snow in deserts, savannas and badlands |
| `snow.freeze-water` | `false` | Freeze water in normally warm biomes, **including oceans and farms** |
| `snow.snowy-new-chunks` | `false` | Generate new chunks already snowy; **that snow and ice stays after winter** |
| `campfire.base-radius` | `4` | Radius before counting coal |
| `campfire.max-fuel` | `20` | How much coal fits |
| `campfire.minutes-per-coal` | `2.0` | Burn time of one coal |
| `campfire.melt-ice` | `false` | Also melt regular ice |
| `campfire.fuel` | coal, charcoal, coal block | Accepted fuel and its worth in coal |

## Good to know

- Grass gets a colder tint, because the biomes really are colder.
- Snowflakes are still visible inside a warm zone, the snow just does not settle there.
- Coal keeps burning while a campfire is put out or its chunk is unloaded.
- Snow that has already fallen does not melt by itself after you remove the plugin.
- Custom biomes from datapacks are left as they are.

---

# Русский

**Снег вместо дождя и костры, которые отгоняют зиму, если подкинуть в них угля.**

Небольшой плагин для Paper, чтобы на сервере было новогоднее настроение.

## Возможности

- Везде, где шёл дождь, идёт снег и ложатся сугробы.
- Факелы и костры топят снег как в ваниле.
- Подкинь угля в костёр, и снег вокруг растает гораздо дальше.
- Всё работает на сервере, игрокам ничего ставить не нужно.
- Биомы в мире не переписываются: убери плагин, и снова пойдёт дождь.

## Как топить костёр

- **ПКМ** углём по горящему костру или просто **брось** уголь в него.
- **Shift + ПКМ** закидывает всю пачку сразу.
- Подходят уголь, древесный уголь и угольный блок (считается за 9).
- Радиус: 4 блока плюс 1 за каждый уголь, максимум 24.
- Один уголь горит 2 минуты, и тёплая зона постепенно сжимается. После перезапуска уголь сохраняется.
- ПКМ **пустой рукой** показывает радиус, остаток времени и огненное кольцо по границе.

## Установка

1. Нужны **Paper 26.2** и Java 25.
2. Положи jar в `plugins`.
3. Перезапусти сервер. `/reload` не подойдёт: биомы загружаются только при старте.

Проверить можно командой `/weather rain`. Настройки лежат в `plugins/WarmWinter/config.yml`, каждая описана по-русски.

## Стоит знать

- Трава становится холоднее по цвету, потому что биомы и правда холоднее.
- Снежинки в тёплой зоне видно, но снег там не ложится.
- Уголь догорает, даже если костёр потушен или его чанк выгружен.
- Уже выпавший снег после удаления плагина сам не растает.
- Биомы из сторонних датапаков не меняются.

## License

[MIT](LICENSE)
