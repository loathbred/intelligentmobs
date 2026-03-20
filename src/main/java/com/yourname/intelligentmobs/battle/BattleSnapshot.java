package com.yourname.intelligentmobs.battle;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Immutable snapshot of the last LeaderBattleManager scan for one clan.
 * Published server-side after every scan; read client-side by BattleMapOverlay.
 * ConcurrentHashMap + immutable fields = safe to read from the render thread in SSP.
 */
public class BattleSnapshot {

    /** Latest snapshot per clan name. Written by server, read by client. */
    public static final ConcurrentHashMap<String, BattleSnapshot> SNAPSHOTS = new ConcurrentHashMap<>();

    // -------------------------------------------------------------------------
    // Record types
    // -------------------------------------------------------------------------

    public static class HordeSnap {
        public final double cx, cz;
        public final int    risk;
        HordeSnap(double cx, double cz, int risk) { this.cx = cx; this.cz = cz; this.risk = risk; }
    }

    public static class SquadSnap {
        public final double  cx, cz;       // captain (or leader) world position
        public final int     power;
        public final boolean isLeaderSquad;
        SquadSnap(double cx, double cz, int power, boolean isLeaderSquad) {
            this.cx = cx; this.cz = cz; this.power = power; this.isLeaderSquad = isLeaderSquad;
        }
    }

    /** A single ghoul that was NOT absorbed into any horde (clump size < MIN_HORDE_SIZE). */
    public static class GhoulSnap {
        public final double cx, cz;
        GhoulSnap(double cx, double cz) { this.cx = cx; this.cz = cz; }
    }

    // -------------------------------------------------------------------------
    // Snapshot fields (all final → immutable)
    // -------------------------------------------------------------------------

    public final String          clanName;
    public final double          leaderX, leaderZ;
    public final List<HordeSnap> hordes;
    public final List<SquadSnap> squads;
    public final List<GhoulSnap> loneGhouls;   // ghouls outside any horde
    public final boolean         battleActive;
    public final String          lastOrder;

    BattleSnapshot(String clanName, double leaderX, double leaderZ,
                   List<HordeSnap> hordes, List<SquadSnap> squads, List<GhoulSnap> loneGhouls,
                   boolean battleActive, String lastOrder) {
        this.clanName     = clanName;
        this.leaderX      = leaderX;
        this.leaderZ      = leaderZ;
        this.hordes       = Collections.unmodifiableList(hordes);
        this.squads       = Collections.unmodifiableList(squads);
        this.loneGhouls   = Collections.unmodifiableList(loneGhouls);
        this.battleActive = battleActive;
        this.lastOrder    = lastOrder;
    }
}
