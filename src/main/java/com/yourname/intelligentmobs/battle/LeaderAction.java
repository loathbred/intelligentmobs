package com.yourname.intelligentmobs.battle;

/**
 * Actions that a leader can assign to individual soldiers.
 * The leader's BattleManager picks a strategy and translates it into
 * these per-soldier actions, which EntityAIExecuteLeaderOrder executes.
 *
 * Add new actions here as siege/combat behaviors are built out.
 */
public enum LeaderAction {

    /** Navigate to formation position; wander slightly when arrived. Default idle state. */
    FOLLOW,

    /** Stay strictly at assigned position. Don't leave even if not in combat. */
    HOLD,

    /** Move to assigned position, then attack any enemy in range. */
    ATTACK,

    /** Flee to assigned position at max speed. Ignores attacks while moving. */
    RETREAT,
}
