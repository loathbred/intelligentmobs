# IntelligentMobs Mod

A Minecraft 1.12.2 Forge mod featuring clan-based intelligent entities with advanced AI, tactical combat, shaft mining, and persistent state across world reloads.

- **Minecraft**: 1.12.2
- **Forge**: 14.23.5.2768
- **MCP Mappings**: stable_39

---

## Table of Contents
- [Entity Types](#entity-types)
- [Clan System](#clan-system)
- [AI & Formation System](#ai--formation-system)
- [Combat System](#combat-system)
- [Block Breaking](#block-breaking)
- [Shaft Mining System](#shaft-mining-system)
- [Nav Blocks](#nav-blocks)
- [Equipment System](#equipment-system)
- [Parry System](#parry-system)
- [Items](#items)
- [Persistence](#persistence)
- [Commands](#commands)
- [Build](#build)

---

## Entity Types

### Leaders (`EntityLeaderBase`)
Subtypes: `EntityZombieLeader`, `EntityHuskLeader`, `EntitySkeletonLeader`, `EntityStrayLeader`

- Command an entire clan; issue formation and battle orders via `LeaderBattleManager`
- Follow a formation captain (`EntityAILeaderFormation`) — cluster near the captain with the most soldiers
- Detect and engage hordes; order squads to attack, hold, or retreat
- Day/night cycle detection — issue different orders at night vs. day
- `EntityAIBreakDoor` + `EntityAICombatBlockBreaking` — can break through obstacles
- Guard mode: recall all soldiers to tight formation
- Full chunk-loading support via `ForgeChunkManager`

### Soldiers (`EntitySoldierBase`)
Subtypes: `EntityZombieSoldier`, `EntityHuskSoldier`, `EntitySkeletonSoldier`, `EntityStraySoldier`

- Assigned to a clan, optionally to a captain, optionally as a captain themselves
- Execute leader-issued orders (FOLLOW / HOLD / ATTACK / RETREAT) via `EntityAIExecuteLeaderOrder`
- Maintain formation around their captain via `EntityAISoldierFormation`
- Execute work tasks (shaft digging, single-block tasks) via `EntityAIWorkTask`
- Combat heal: flee and eat when health drops below 50% (`EntityAICombatHeal`)
- `EntityAICombatBlockBreaking` — break any non-bedrock block when chasing a target
- Supersquad system: captains can be soft-merged under an effective captain; sub-captains keep their soldiers but also follow the effective captain

### Ghouls (`EntityGhoul`)
- Hostile to all mobs except ghouls, spiders, creepers, and endermen
- Burns in sunlight; gains Wither III when exposed to sky during day
- Random spawn buffs (Speed, Strength, or Regeneration, 20% chance each)
- Random attack debuffs on hit: Poison, Hunger, Slowness, Weakness, Blindness, or Nausea (5% each)
- Drops bone + rotten flesh to clan resources when killed by a leader or soldier
- `EntityAIGhoulBlockBreaking` — breaks whitelisted blocks when chasing a target
- Retargets closest valid mob every 2.5 seconds

---

## Clan System

### Structure
```
Leader (1 per clan)
  ├─ Captain (squad leader, optional)
  │   └─ Soldiers (assigned to this captain)
  ├─ Captain ...
  └─ Unassigned Soldiers
```

### Clan Data (`Clan.java`)
Each clan tracks:
- **Resources**: bone, rotten flesh, wood, stone, iron, food, gold, diamond, emerald, coal (10 resource slots)
- **Population** and **player affinity**
- **Clan relations** — relationship score per other clan name
- **Unlocked technology** — list of integer tech IDs
- **Worshiped god**, **race**, **specialization**, **hat level**
- **Base location** (BlockPos)
- **Soldier UUID set** — all soldiers belonging to this clan
- **Location memory** — named BlockPos map (e.g. known waypoints)
- **Inventory** — list of ItemStacks

### ClanManager (`ClanManager.java`)
- Global singleton per world, persisted via `WorldSavedData`
- Maps entity UUID → clan name for O(1) clan lookups
- Tracks max leaders and next clan number

---

## AI & Formation System

### Soldier AI (priority order)
| Priority | Task | Mutex |
|---|---|---|
| 0 | Swimming | 0 |
| 1 | `EntityAISoldierFormation` — navigate to captain | 0 |
| 2 | `EntityAIRetreat` — flee + limit aggro on RETREAT order | 0 |
| 3 | `EntityAICombatHeal` — flee and eat when below 50% HP | 0 |
| 5 | `EntityAICombatBlockBreaking` — break obstructing blocks | 0 |
| 8 | `EntityAIWorkTask` — execute assigned shaft/block task | 1 |
| 9 | `EntityAIAttackMeleeExtended` — melee combat | 1 |
| 10 | `EntityAIEatFood` — passive healing out of combat | 0 |
| 11 | `EntityAIMoveTowardsRestriction` | 1 |
| 12 | `EntityAIExecuteLeaderOrder` — move to leader-assigned position | 1 |
| 13 | `EntityAIStayNearLeader` — passive 25-block follow | 1 |
| 14 | `EntityAIWanderConditional` — disabled during formations | 1 |
| 15 | Watch + LookIdle | 0 |
| 16 | `EntityAIPassiveHerbCollect` | 0 |

### Leader AI (priority order)
| Priority | Task |
|---|---|
| 0 | Swimming |
| 1 | `EntityAIDebugPathfinding` (debug command toggle) |
| 2 | `EntityAILeaderFormation` — follow captain with most soldiers |
| 4 | `EntityAICombatHealLeader` — flee + eat after melee hit |
| 5 | `EntityAICombatBlockBreaking` — break any obstructing block |
| 6 | `EntityAIBreakDoor` |
| 7 | `EntityAIAttackMeleeExtended` |
| 8 | `EntityAIEatFoodLeader` |
| 9 | `EntityAIMoveTowardsRestriction` |
| 14 | Watch + LookIdle |
| 15 | `EntityAIPassiveHerbCollect` |

### Supersquad / Squad Merge
- `mergeSquadInto(effectiveCaptain)` — soft-merges a sub-captain under another captain
- Sub-captain retains command of their own soldiers but also follows the effective captain
- `EntityAIExecuteLeaderOrder` is suppressed on merged sub-captains to prevent stale-order conflicts with `EntityAISoldierFormation`
- Merge state cleared in `mergeSquadInto()` to prevent stale position assignments

---

## Combat System

### LeaderBattleManager
Runs every 40 ticks on the server while the leader has a living attack target.

- Scans for hostile hordes within follow range
- **Flank detection**: categorises hordes by `risk` (size × proximity)
- **Default**: directs the squad to engage the nearest/weakest threat
- Issues per-soldier actions: FOLLOW, HOLD, ATTACK, RETREAT
- Sends colored chat announcements to nearby players
- `orderSquadAttack(squad, horde, world)` — assigns ATTACK positions spread around horde center

### Per-Soldier Battle Orders
`LeaderAction` enum: `FOLLOW`, `HOLD`, `ATTACK`, `RETREAT`

- Stored on each soldier as `leaderAssignedAction` + `leaderAssignedPosition`
- Executed by `EntityAIExecuteLeaderOrder` (priority 12, mutex 1)
- Persisted in NBT — orders survive world reload

### Force Return
- Leader can set `forceReturn=true` + `forceReturnTarget` on a captain
- `EntityAISoldierFormation` (priority 1) overrides formation navigation to return first
- Persisted in NBT

### Combat Behaviors
- **Extended melee reach** — `EntityAIAttackMeleeExtended` hits targets slightly beyond vanilla range
- **Horde mode** — soldiers re-target closest hostile after each hit
- **Weapon draw** — force weapon in hand regardless of attack target
- **2× attack speed** — 15-tick cooldown vs. 30-tick vanilla
- **Combat heal** — soldiers/leaders flee + eat when health drops below 50%

---

## Block Breaking

### Ghoul Block Breaking (`EntityAIGhoulBlockBreaking`)
- Activates when ghoul has a living target more than 1 block away and a block is in the way
- Only breaks blocks on the **JSON whitelist** (`assets/intelligentmobs/ghoul_breakable_blocks.json`)
- Whitelist covers: all wood door variants, fence gates, planks, logs, fences, glass, glass panes, cobblestone, stone, stairs, slabs, chests, crafting tables, etc.
- Break speed: `1 / hardness / 30` per tick (glass ≈ 0.45s, wood door ≈ 4.5s)
- No drops on break; plays `ENTITY_ZOMBIE_ATTACK_DOOR_WOOD` on completion
- Arm swing + crack sound + break animation every 5 ticks

### Soldier & Leader Block Breaking (`EntityAICombatBlockBreaking`)
- Shared by both `EntitySoldierBase` and `EntityLeaderBase`
- **No whitelist** — breaks any block with hardness ≥ 0 (bedrock with hardness -1 is skipped)
- Slightly faster than ghouls: `1 / hardness / 20`
- Same visual feedback pattern (arm swing, crack sound, break animation)
- Completely separate from `EntityAIWorkTask` (shaft digging) and `EntityAIBreakDoor`
- Mutex 0 — runs concurrently alongside movement and attack AIs

### Whitelist Format (`ghoul_breakable_blocks.json`)
```json
{
  "breakable_blocks": [
    "minecraft:wooden_door",
    "minecraft:planks",
    ...
  ]
}
```
Loaded once at mod pre-init via `GhoulBreakableBlocks.getInstance().load()`.

---

## Shaft Mining System

A pre-planned, multi-soldier coordinated digging system.

### Architecture: SCAN → MARK → DISTRIBUTE

**SCAN** — Compute the complete shaft geometry upfront:
- Staircase stepping downward at configurable depth
- Every 10 steps: a turn room (N×N horizontal square) before changing direction 90° clockwise
- Columns starting above holes or liquid are skipped
- Breadcrumb waypoints stored at shaft entrance + each turn room

**MARK** — Pre-scan every planned block's 6 faces for ores/gravel:
- Ore positions cached in `shaftToOres` (shaft block → adjacent ores)
- Ores below shaft floor tracked in `floorFillPositions` for cobblestone backfill

**DISTRIBUTE** — Round-robin columns to soldiers:
- Each soldier gets a `Deque<BlockPos>` queue
- Dynamic ore queue (`dynamicOres`) drained before the pre-planned queue

### Per-Soldier Task
`ShaftDigTask` extends `SingleBlockTask`:
- Caches current block position and state to survive the break animation
- Reports completion to `ShaftProject.onBlockBroken()` which pushes adjacent ores dynamically
- Resolves project reference lazily by UUID

### 5-Second Soldier Check (`tickCheck`)
Runs every 100 ticks via `IntelligentMobsMod` world tick handler:
- Checks whether each assigned soldier is inside the shaft (`plannedPositions` O(1) lookup)
- **Outside + multi-soldier**: hold dig task, navigate to a random inside soldier
- **Outside + single-soldier**: start 10-second abandon countdown; cancel project if countdown expires
- **Back inside**: reset countdown, restore `ShaftDigTask`
- **All soldiers 5+ blocks deep**: seal entrance with `BlockNavSolidGlass` sheet

### Entrance Sealing
- Horizontal sheet of `BlockNavSolidGlass` at shaft entrance Y, N wide × 4 deep
- Removed automatically on project `complete()` or `cancel()`
- Removed when a mining problem is encountered

### Full NBT Persistence
All ShaftProject state persists across world reloads:
- Soldier block queues, dynamic ore queues, planned positions, column bases
- `shaftToOres`, `queuedOres`, `floorFillPositions`, waypoints, ore counts
- `entranceSealed`, `abandonChecksRemaining`, `firstBreakY`, `stoneCount`
- On reload, `ShaftDigTask` is re-assigned to each soldier so they resume immediately

---

## Nav Blocks

Two block types for controlling mob pathfinding:

### `BlockNavSolid` (`nav_solid`)
- Invisible, no collision box, no light opacity
- `PathNodeType.BLOCKED` — all mobs route around it
- Explosion-resistant (resistance 6,000,000), instant-break by hand
- Use case: invisible corridors, barricades

### `BlockNavSolidGlass` (`nav_solid_glass`)
- Same nav and collision properties as `BlockNavSolid`
- Renders with a cross/plant model using the vanilla glass texture — visible for debugging
- Use case: shaft entrance seals (visible during development)

Both blocks are registered with a `ModCreativeTab` entry and obtainable via `/give`.

---

## Equipment System

### Weapons
- Each soldier/leader has an assigned `weapon` (item registry name) with `weaponDurability` and `weaponEnchanted` flag
- Auto-equip on spawn and after world reload
- `weaponDrawn` flag forces weapon in main hand regardless of combat state

### Tools
- Assigned `tool` (item registry name) with `toolDurability`
- Drives break-speed bonus in `EntityAIWorkTask` via `ToolHelper`
- `ToolHelper` provides tool-type detection (AXE, PICKAXE, SHOVEL, HOE) and material multiplier (wood 1×, stone 2×, iron 3×, diamond 4×, gold 6×)

### Armor
- Captains auto-equip an unbreakable golden helmet on spawn
- Crude armor (`ItemCrudeArmor`) craftable item type

### Building Materials
- Each soldier stores a `buildingBlock` (registry name) and `buildingBlockCount`
- Used by construction work tasks

---

## Parry System

Player-facing defensive mechanic:

- `ItemParrySword` (`crude_sword`) — sword with parry capability
- `ParryHandler` — server-side: detects incoming melee attacks, applies parry window
- `ParryClientHandler` — client-side: tracks parry input state
- `ParryClientState` — syncs parry timing between client and server
- `PacketParryState` / `PacketSetAttackTicker` — network packets for parry sync
- `BattleMapOverlay` — client HUD overlay (WIP)
- `DebugHudOverlay` — client debug display

---

## Items

| Item | Registry Name | Description |
|---|---|---|
| `ItemParrySword` | `crude_sword` | Sword with parry window mechanic |
| `ItemCrudeArmor` | `crude_chestplate` | Basic craftable chestplate |

---

## Persistence

All state survives world save/reload:

### Entity NBT (`EntitySoldierBase` / `EntityLeaderBase`)
Soldiers persist: clan, soldierID, weapon, tool, food, building materials, captain UUID, squad lists, merge state, `weaponDrawn`, `forceReturn` + target, `leaderAssignedAction` + position

Leaders persist: clan, weapon, tool, food, guard mode, formation captain UUID, `ticksAlive`, `wasDaytime`, `dayNightInitialized`

### World Saved Data (`TaskPersistenceData`)
Stored in world's `MapStorage` under `intelligent_mobs_tasks`:
- All active `SingleBlockTask` assignments per soldier UUID
- All active `ShaftProject` instances with full state (see Shaft Mining)

### ClanManager (`WorldSavedData`)
- All clans with resources, inventory, relations, technology, members

---

## Commands

| Command | Description |
|---|---|
| `/clan list` | List all clans |
| `/clan info <name>` | Clan details (resources, population, members) |
| `/clan create <name>` | Create a new clan |
| `/clan delete <name>` | Delete a clan |
| `/clan join <name>` | Assign nearby entity to clan |
| `/spawnsoldier <clan> [type]` | Spawn a soldier for a clan |
| `/spawnleader <clan> [type]` | Spawn a leader for a clan |
| `/promotecaptain <soldierID>` | Promote soldier to captain; auto-assigns unassigned soldiers |
| `/order <clan> <action> [args]` | Issue orders to all soldiers in a clan |
| `/nightorders <clan> <action>` | Set orders to execute automatically at night |
| `/task <soldierID> <taskType> [args]` | Assign a specific work task to a soldier |
| `/digshaft <clan> <x> <y> <z> <direction> <depth>` | Start a shaft mining project |
| `/leaderguardmode <clan> <on/off>` | Toggle leader guard mode (forces formations) |
| `/clanresource <clan> <resource> <amount>` | Set a clan resource value |
| `/soldiersettings <soldierID> <setting> <value>` | Configure soldier settings (hordeMode, weaponDrawn, etc.) |
| `/debug state <clan>` | Dump all soldier states (role, position, path, task, orders) to server log |
| `/debug leader <clan>` | Debug leader pathfinding state |

---

## Build

```bash
./gradlew build          # Compile and build JAR → build/libs/
./gradlew runClient      # Launch game client for testing
./gradlew setupDecompWorkspace  # First-time workspace setup
```

Requires **Java 8 64-bit** (JDK, not JRE). Tested with Adoptium Temurin 8.

---

**Last Updated**: March 2026
