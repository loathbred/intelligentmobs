# RaceWars Mod

A Minecraft 1.12.2 Forge mod featuring intelligent clan-based combat entities with advanced AI, formations, and tactical behaviors.

## Table of Contents
- [Core Features](#core-features)
- [Clan System](#clan-system)
- [Combat System](#combat-system)
- [Formation System](#formation-system)
- [AI Behaviors](#ai-behaviors)
- [Work System](#work-system)
- [Equipment System](#equipment-system)
- [Commands](#commands)
- [Technical Details](#technical-details)

---

## Core Features

### Intelligent Soldiers & Leaders
- **Persistent entities** - Never despawn, maintain their state
- **Enhanced mobility** - 10% base movement speed increase, 20% bonus in water
- **Enhanced combat** - 2x attack speed, extended melee reach
- **Smart pathfinding** - Long-distance checkpoint navigation, water avoidance

### Entity Types
- **Leaders** - Command entire clans, issue orders, coordinate tactics
- **Captains** - Lead squads of soldiers, position around leader
- **Soldiers** - Follow captains or leader, execute work tasks

---

## Clan System

### Hierarchy
```
Leader (1 per clan)
  ├─ Captain Squad 1 (up to 3 captains per clan)
  │   └─ Soldiers (assigned to captain)
  ├─ Captain Squad 2
  │   └─ Soldiers
  └─ Unassigned Soldiers
```

### Clan Management
- **UUID-based relationships** - Persistent soldier-captain-leader links
- **Auto-squad assignment** - Unsquadded soldiers automatically assigned when captain promoted
- **Clan identification** - Custom names, color-coded chat messages
- **Visual markers** - Captains wear golden helmets

---

## Combat System

### Combat Modifiers
Auto-activate when leader detects hostiles:
- **Horde Mode** - Switch aggro to closest hostile after each hit
- **Guard Leader Formation** - Form evenly spaced formation around leader
- **Avoid Clumping** - Maintain 1-block spacing between soldiers
- **Auto-Equip Swords** - Arm unarmed soldiers when hostiles detected

### Combat Behaviors
- **Face-target-while-retreating** - Attack while backing away from threats
- **No shield blocking delay** - Attack players regardless of shield state
- **Concurrent AI execution** - Can attack while in formations/retreating (mutex 0 on positioning AI)
- **Extended melee reach** - Configurable attack range
- **2x attack speed** - 15-tick cooldown (vs 30-tick vanilla)

### Tactical Retreat
- **Horde Avoidance** - Retreat from 4+ hostiles within 12 blocks while attacking
- **Low Health Retreat** - Fall back to leader when health < 40%
- **Distance Retreat** - Return to leader if too far (>40 blocks)
- **Guard Mode Return** - Leader can call all soldiers back

---

## Formation System

### Captain Guard Formation
- **Activation** - Night time OR guard mode enabled
- **Positioning** - Captains arrange evenly around leader
  - Captain 0: 90° to leader's right (perpendicular)
  - Captain 1: 270° to leader's left (perpendicular)
  - Captain 2: 180° behind leader
- **Relative to facing** - Positions rotate with leader's yaw direction
- **Distance** - 5 blocks from leader
- **Concurrent attacks** - Mutex 0 allows attacking while maintaining position

### Soldier Formation
- **Activation** - Night time OR guard mode enabled
- **Positioning** - Soldiers position near their captain
  - Distance based on soldier ID
  - Spread around captain in circular pattern
- **Follow during day** - Disabled during daytime to allow normal following behavior

### Anti-Clumping System
- **1-block minimum spacing** - Soldiers avoid standing too close together
- **Low priority** - Only activates when no higher-priority tasks active
- **Optional** - Can be toggled per soldier

---

## AI Behaviors

### Movement AI (Priority Order)
1. **Swimming** (Priority 0) - Always active, basic water navigation
2. **Water Escape** (Priority 1) - Exit water to safe positions 2+ blocks from edge
3. **Captain Guard** (Priority 2) - Captains position around leader
4. **Soldier Formation** (Priority 3) - Soldiers position near captain
5. **Horde Avoidance** (Priority 4) - Retreat from large enemy groups
6. **Retreat to Leader** (Priority 5) - Low health or distance fallback
7. **Guard Mode Return** (Priority 6) - Leader recall command
8. **Work Tasks** (Priority 7) - Execute assigned work
9. **Attack Melee** (Priority 8) - Engage hostile targets
10. **Eat Food** (Priority 9) - Heal when damaged
11. **Stay Near Leader** (Priority 11) - Passive 25-block radius
12. **Wander** (Priority 12) - Disabled during formations
13. **Avoid Clumping** (Priority 14) - Maintain spacing
14. **Guard Leader Formation** (Priority 15) - Low-priority formation

### Targeting AI
1. **Hurt By Target** - Retaliate against attackers
2. **Nearest Player** - Target hostile players
3. **Nearest Ghoul** - Target ghoul entities

### Special Behaviors
- **Captains skip "Stay Near Leader"** - Use dedicated guard formation instead
- **Wandering disabled in formations** - Prevents interference with positioning
- **Eat during retreat** - Can consume food while falling back to leader

---

## Work System

### Work Tasks
- **Building** - Construct with assigned building blocks
- **Wood Gathering** - Chop trees, 3-second timeout if stuck on log
- **Food Collection** - Gather food items

### Work Inventory
- **Building blocks** - Type and count (e.g., 100 cobblestone)
- **Food** - Type and count (e.g., 10 bread)
- **Weapons** - Assigned weapon with durability tracking

### Resource Management
- **Auto-equip weapons** - Soldiers maintain their assigned weapon
- **Food consumption** - Heal 4 HP per food item
- **Inventory persistence** - Resources saved with entity NBT

---

## Equipment System

### Weapon System
- **Auto-equip on spawn** - Soldiers equip assigned weapon automatically
- **Durability tracking** - Weapons maintain damage value
- **Enchantment support** - Placeholder for future enchantment system
- **Unbreakable option** - Can mark weapons as indestructible

### Armor System
- **Captain helmets** - Auto-equip unbreakable golden helmet
- **Persistent equipment** - Armor survives world reload

### Sword Equipment Handler
- **Mass equipping** - Equip entire clan/squad with swords
- **Priority system** - Stone sword > wooden sword > stick
- **Smart distribution** - Only equip unarmed soldiers

---

## Commands

### Promote Captain
```
/promotecaptain <soldier_id>
```
- Promotes soldier to captain
- Auto-assigns unsquadded soldiers to new captain
- Equips golden helmet
- Announces promotion to nearby players

### Combat Modifiers
- Auto-activated by EntityAIProtectMe when hostiles detected
- Manual toggle commands (implementation varies)

---

## Technical Details

### Pathfinding Improvements

#### Water Edge Bobbing Prevention (3 Layers)
1. **Proactive Escape** - EntityAIGetOutOfWater targets positions 2+ blocks from water
2. **Fast Detection** - 2-second timeout detects stuck entities
3. **Smart Recovery** - Actively pathfind away from water when stuck near it

#### Stuck Detection System
- **Position tracking** - Monitor entity BlockPos every tick
- **40-tick timeout** - Detect stuck after 2 seconds without movement
- **Water awareness** - Check if stuck near water (3-block radius)
- **Active recovery** - Calculate water center and move 4 blocks in opposite direction

#### Dynamic Water Pathfinding
- **Enable swimming in water** - `setCanSwim(true)` when entity.isInWater()
- **Disable on land** - `setCanSwim(false)` to avoid water in pathfinding
- **20% water speed boost** - Applied via attribute modifier

#### Checkpoint Pathfinding
- **Long-distance navigation** - Break 50+ block paths into checkpoints
- **Lightweight** - Reduce pathfinding overhead
- **Intermediate targets** - Navigate to checkpoint, then recalculate

### AI Mutex System

#### Mutex Bits Explained
- **Mutex 0** - No conflicts, can run concurrently with all other AI
- **Mutex 1** - Movement only, conflicts with other movement AI
- **Mutex 3** - Movement + looking (1 + 2), used by attack/work AI

#### Concurrent Attack Design
All positioning/retreat/formation AI use **mutex 0** to allow concurrent attack execution:
- EntityAICaptainGuardLeader (mutex 0)
- EntityAISoldierFormation (mutex 0)
- EntityAILeaderRetreat (mutex 0)
- EntityAIGuardModeReturn (mutex 0)
- EntityAIHordeAvoidance (mutex 0)
- EntityAIRetreatToLeader (mutex 0)
- EntityAIGuardLeaderFormation (mutex 0)
- EntityAIAvoidClumping (mutex 0)
- EntityAIGetOutOfWater (mutex 0)

This allows entities to:
- Attack while retreating
- Attack while in formation
- Attack while avoiding clumps
- Attack while escaping water

### Captain Positioning Math

Captains position relative to leader's facing direction:
```java
double relativeAngle = 90.0D + soldierID * 180.0D;
double totalAngle = Math.toRadians(leader.rotationYaw + relativeAngle);
double offsetX = -Math.sin(totalAngle) * GUARD_DISTANCE;
double offsetZ = Math.cos(totalAngle) * GUARD_DISTANCE;
```

- **Captain 0**: relativeAngle = 90° → Right side
- **Captain 1**: relativeAngle = 270° → Left side
- **Captain 2**: relativeAngle = 450° (= 90°) → Cycles back

### Performance Optimizations

#### Periodic Checks
- Horde detection: Every 30 ticks (1.5 seconds)
- Stay near leader: Every 100 ticks (5 seconds)
- Stuck detection: Every tick (but only tracks position)
- Water escape: Every 10 ticks (0.5 seconds)

#### Lightweight Algorithms
- **AABB queries** - Fast entity proximity checks
- **Distance squared** - Avoid expensive sqrt() when possible
- **Early returns** - Skip expensive checks when conditions not met
- **Cooldown timers** - Prevent excessive recalculation

#### Memory Management
- **Entity list copies** - Prevent ConcurrentModificationException
- **Null checks** - Handle entity unload gracefully
- **Path caching** - Reuse navigation paths when possible

---

## Entity Attributes

### Base Stats (EntitySoldierBase)
- **Max Health**: 20 HP (10 hearts)
- **Movement Speed**: 0.253 (10% faster than zombie's 0.23)
- **Attack Damage**: 3.0 (1.5 hearts)
- **Armor**: 2.0 (1 armor point)
- **Follow Range**: 35 blocks
- **Experience Value**: 5 XP

### Movement Speed Modifiers
- **Base**: 0.253 (10% increase over vanilla zombie)
- **In Water**: +20% (0.303 total)
- **Formations/Retreat**: 1.0x multiplier (matches base speed)
- **Water Escape**: 1.2x multiplier (faster escape)

---

## Known Behaviors

### Formation Activation
Formations (captain guard + soldier formation) activate when:
```java
leader.isGuardMode() || !world.isDaytime()
```
- **Night time (0-12000 ticks)**: Formations active
- **Day time (12000-24000 ticks)**: Formations inactive, soldiers follow normally
- **Guard mode enabled**: Formations always active

### Chat Announcements
Leaders send chat messages to nearby players (64 blocks) for:
- Horde detection: "Horde detected! X enemies nearby. Fall back!"
- Combat mode activation: "Arm yourselves! X soldiers equipped."
- Promotion: "Soldier X promoted to captain! Y soldiers auto-assigned."

### Edge Cases
- **Soldiers stuck in water**: Send chat message after 20 seconds
- **Wood chopping timeout**: Move to next tree after 3 seconds
- **No valid land position**: EntityAIGetOutOfWater won't activate
- **Captain without squad**: Still positions around leader normally

---

## Files Reference

### Core Entity Classes
- `EntitySoldierBase.java` - Base soldier entity with all AI tasks
- `EntityLeaderBase.java` - Leader entity (extends EntityMob)
- `EntityGhoul.java` - Enemy entity type

### AI Tasks
- `EntityAIAttackMeleeExtended.java` - Extended reach melee combat
- `EntityAICaptainGuardLeader.java` - Captain formation positioning
- `EntityAISoldierFormation.java` - Soldier formation positioning
- `EntityAIHordeAvoidance.java` - Retreat from large enemy groups
- `EntityAIRetreatToLeader.java` - Low health/distance fallback
- `EntityAIGuardModeReturn.java` - Leader recall command
- `EntityAIStayNearLeader.java` - Passive proximity maintenance
- `EntityAIGetOutOfWater.java` - Water escape behavior
- `EntityAIWanderConditional.java` - Formation-aware wandering
- `EntityAIAvoidClumping.java` - Spacing maintenance
- `EntityAIGuardLeaderFormation.java` - Low-priority formation
- `EntityAIProtectMe.java` - Combat modifier auto-activation
- `EntityAIGatherWood.java` - Tree chopping with timeout
- `EntityAIEatFood.java` - Healing via food consumption
- `EntityAIWorkTask.java` - Work order execution

### Support Classes
- `PathfindingHelper.java` - Checkpoint pathfinding utilities
- `SwordEquipmentHandler.java` - Mass weapon equipping
- `ClanManager.java` - Clan data management
- `Clan.java` - Clan data structure

### Commands
- `CommandPromoteCaptain.java` - Captain promotion with auto-squad

### Documentation
- `COMBAT_MODIFIERS.md` - Combat modifier system reference
- `README.md` - This file

---

## Version Information

- **Minecraft Version**: 1.12.2
- **Forge Version**: 14.23.5.2768
- **MCP Mappings**: stable_39
- **ForgeGradle**: 2.3.4

---

## Development Notes

### Recent Improvements (Latest Session)
1. **Fixed captain spinning** - Captains skip EntityAIStayNearLeader
2. **Fixed water edge bobbing** - 3-layer prevention system
3. **Fixed attack blocking** - All positioning AI now use mutex 0
4. **Fixed horde attack** - EntityAIHordeAvoidance mutex 0
5. **Improved stuck detection** - 2-second timeout with smart recovery
6. **Added water escape AI** - Priority 1, pathfind 2+ blocks from water

### Build Notes
```bash
./gradlew build          # Compile and build JAR
./gradlew runClient      # Test in development environment
./gradlew setupDecompWorkspace  # Setup workspace
```

---

## Future Enhancements

### Potential Features
- Enchantment system for weapons
- Advanced squad tactics (flanking, pincer movements)
- Ranged combat AI
- Building construction AI improvements
- Resource gathering optimization
- Leader combat AI (currently basic)
- Dynamic difficulty scaling
- Faction relationships
- Territory control

### Performance Targets
- Support 100+ soldiers per clan
- Minimal TPS impact
- Efficient pathfinding at scale
- Memory-efficient entity tracking

---

## Credits

Developed for Minecraft 1.12.2 using Forge modding framework.

Built with assistance from Claude (Anthropic AI) for AI behavior design and optimization.

---

**Last Updated**: February 2026
