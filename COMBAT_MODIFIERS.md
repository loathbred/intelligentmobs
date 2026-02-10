# Combat Modifier System

## Auto-Activation on Hostile Detection

When the leader detects hostile entities (ghouls, enemy clans, etc.) within 25 blocks, the **EntityAIProtectMe** system automatically activates ALL combat modifiers for the entire clan.

### Combat Modifiers Activated Automatically

1. **Horde Mode** (`setHordeMode(true)`)
   - Soldiers retreat from groups of 4+ enemies
   - Face threats while backing away
   - Continue attacking during retreat
   - Lightweight: checks every 1.5 seconds

2. **Guard Leader Formation** (`setGuardLeaderFormation(true)`)
   - Captains guard leader at defensive positions (East/West)
   - Only active during night or guard mode
   - Distance: 4 blocks from leader
   - Face threats while maintaining position

3. **Avoid Clumping** (`setAvoidClumping(true)`)
   - Soldiers maintain 2-block spacing from each other
   - Prevents bunching up during combat
   - Lightweight: checks every 5 seconds

4. **Auto-Equip Swords** (if unarmed)
   - Automatically equips soldiers with swords from clan resources
   - Priority: Stone sword > Wood sword
   - Only triggers if soldiers are unarmed AND hostiles detected
   - Announces: "[Clan Leader] Arm yourselves! X soldiers equipped."

### Manual Combat Commands

These can be issued manually via commands:

- `/soldiersettings <clan> hordemode <true|false>` - Toggle horde retreat behavior
- `/soldiersettings <clan> guardformation <true|false>` - Toggle defensive formations
- `/soldiersettings <clan> avoidclumping <true|false>` - Toggle spacing behavior
- `/soldiersettings <clan> pathfindwater <true|false>` - Toggle water pathfinding
- `/order <clan> equipswords` - Manually equip all soldiers with swords
- `/leaderguardmode <clan> <true|false>` - Enable full retreat mode

## Combat Behavior Improvements

### Face Targets While Retreating

ALL retreat and formation AI tasks now make entities face their attack target while moving backwards:

1. **EntityAIRetreatToLeader** (soldiers retreating to captain/leader)
   - Faces attack target during retreat
   - Can attack while moving backwards
   - Eats food while retreating

2. **EntityAILeaderRetreat** (leader retreat)
   - Faces enemies during guard mode retreat
   - Slow backwards walk at 0.6x speed in normal combat
   - Full retreat at 1.0x speed in guard mode

3. **EntityAIHordeAvoidance** (retreat from large groups)
   - Faces nearest threat while backing away
   - Allows attacking during horde retreat
   - Announces horde detection to players

4. **EntityAISoldierFormation** (soldiers maintaining captain formation)
   - Faces attack target while returning to formation
   - Allows combat within formation distance
   - Only prevents chasing enemies >5 blocks from captain

5. **EntityAICaptainGuardLeader** (captains guarding leader)
   - Faces attack target while moving to guard position
   - Maintains defensive formation around leader
   - Can attack while positioned

### Attack AI Improvements

Fixed mutex conflicts that prevented attacking:

1. **Leader Attack Fix**
   - Changed EntityAILeaderRetreat mutex from 1 to 0
   - Only activates in guard mode (not during normal combat)
   - Allows EntityAIAttackMeleeExtended to run concurrently
   - **Result:** Leaders now attack normally in combat

2. **Captain Attack Fix**
   - Changed EntityAICaptainGuardLeader mutex from 1 to 0
   - Allows attack AI to run while maintaining guard position
   - **Result:** Captains can attack while guarding leader

3. **Soldier Formation Attack Fix**
   - Changed EntityAISoldierFormation mutex from 1 to 0
   - Allows attack AI to run while maintaining formation
   - **Result:** Soldiers can attack while staying near captain

### Formation Activation Changes

Formations are now **conditional** instead of always active:

- **EntityAISoldierFormation**: Only active during night OR guard mode
- **EntityAICaptainGuardLeader**: Only active during night OR guard mode
- **Benefit**: During daytime non-combat, soldiers can follow leader freely via EntityAIStayNearLeader

## Technical Details

### Auto-Activation Trigger (EntityAIProtectMe)

```java
// Triggered when:
- Ghouls detected within 25 blocks
- TODO: Enemy clan soldiers/leaders detected
- TODO: Hostile players detected

// Actions taken:
1. Enable hordemode for all soldiers
2. Enable guardformation for all soldiers
3. Enable avoidclumping for all soldiers
4. Check if soldiers are unarmed
5. Auto-equip swords if unarmed AND clan has resources
6. Call captains to protect leader (within 3 blocks)
7. Announce threat to nearby players
```

### Mutex Bits Configuration

- **Mutex 0**: No mutex - allows concurrent AI tasks
- **Mutex 1**: Movement only
- **Mutex 2**: Looking only
- **Mutex 3**: Movement + Looking (1 + 2)

**Changed to Mutex 0** (no conflicts):
- EntityAILeaderRetreat (was 1)
- EntityAICaptainGuardLeader (was 1)
- EntityAISoldierFormation (was 1)
- EntityAIProtectMe (already 0)

**Result:** Attack AI (mutex 3) can now run concurrently with positioning AI

### Face Target Implementation

All retreat/formation AI tasks use:
```java
EntityLivingBase attackTarget = entity.getAttackTarget();
if (attackTarget != null) {
    entity.getLookHelper().setLookPositionWithEntity(attackTarget, 30.0F, 30.0F);
}
```

This makes entities:
- Look at their target while moving
- Attack while walking backwards
- Maintain combat readiness during repositioning

## Summary of Changes

### Files Modified

1. **EntityAIProtectMe.java**
   - Added `activateCombatMode()` method
   - Auto-enables hordemode, guardformation, avoidclumping
   - Auto-equips swords if soldiers unarmed
   - Logs combat activation to console

2. **EntityAIRetreatToLeader.java**
   - Added face-target logic in updateTask()
   - Soldiers face attack target while retreating

3. **EntityAILeaderRetreat.java**
   - Changed mutex from 1 to 0
   - Only activates in guard mode (not normal combat)
   - Allows concurrent attack AI

4. **EntityAICaptainGuardLeader.java**
   - Changed mutex from 1 to 0
   - Added face-target logic in updateTask()
   - Only activates during night or guard mode
   - Allows concurrent attack AI

5. **EntityAISoldierFormation.java**
   - Changed mutex from 1 to 0
   - Only activates during night or guard mode
   - Allows concurrent attack AI
   - Already had face-target logic

6. **EntityAIHordeAvoidance.java**
   - Already had face-target logic (no changes needed)

### Combat Modifier List

**Automatically Activated on Hostile Detection:**
1. Horde Mode
2. Guard Leader Formation
3. Avoid Clumping
4. Auto-Equip Swords (if unarmed)

**Manual Settings Available:**
1. Path Find Water
2. Guard Mode (leader full retreat)

**Total Combat Modifiers:** 6 behaviors
