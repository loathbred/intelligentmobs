package com.yourname.intelligentmobs.order;

import com.yourname.intelligentmobs.IntelligentMobsMod;
import com.yourname.intelligentmobs.clan.Clan;
import com.yourname.intelligentmobs.command.CommandOrder;
import com.yourname.intelligentmobs.entity.EntityLeaderBase;
import com.yourname.intelligentmobs.entity.EntitySoldierBase;
import com.yourname.intelligentmobs.task.ShaftDigTask;
import com.yourname.intelligentmobs.task.ShaftProject;
import com.yourname.intelligentmobs.task.SingleBlockTask;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.*;

/**
 * Day plan system - a queue of timed order steps that the leader executes during daytime.
 * Each step contains one or more simultaneous orders that run for a set duration.
 * When a step's timer expires, its orders are cancelled and the next step begins.
 */
public class DayPlan {
    // Active plans per clan
    private static final Map<String, DayPlan> ACTIVE_PLANS = new HashMap<>();

    private final String clanName;
    private final Clan clan;
    private final List<DayPlanStep> steps;
    private int currentStepIndex;
    private int stepTicksRemaining;
    private boolean active;
    private boolean stepInitialized;

    public DayPlan(String clanName, Clan clan) {
        this.clanName = clanName;
        this.clan = clan;
        this.steps = new ArrayList<>();
        this.currentStepIndex = 0;
        this.stepTicksRemaining = 0;
        this.active = false;
        this.stepInitialized = false;
    }

    /**
     * Add a step to the plan
     */
    public void addStep(DayPlanStep step) {
        steps.add(step);
    }

    /**
     * Start executing the plan
     */
    public void start() {
        if (steps.isEmpty()) return;
        currentStepIndex = 0;
        active = true;
        stepInitialized = false;
        ACTIVE_PLANS.put(clanName, this);
        IntelligentMobsMod.logger.info("DayPlan started for " + clanName + " with " + steps.size() + " steps");
    }

    /**
     * Cancel the plan and all active orders
     */
    public void cancel(World world) {
        if (!active) return;

        // Cancel current step's orders
        cancelCurrentStepOrders();

        active = false;
        ACTIVE_PLANS.remove(clanName);
        IntelligentMobsMod.logger.info("DayPlan cancelled for " + clanName);
    }

    /**
     * Called every 20 ticks (1 second) to update the plan
     */
    public void update(World world) {
        if (!active || currentStepIndex >= steps.size()) {
            active = false;
            ACTIVE_PLANS.remove(clanName);
            return;
        }

        DayPlanStep currentStep = steps.get(currentStepIndex);

        // Initialize the step if needed
        if (!stepInitialized) {
            initializeStep(currentStep, world);
            stepTicksRemaining = currentStep.getDurationTicks();
            stepInitialized = true;
            IntelligentMobsMod.logger.info(
                "DayPlan " + clanName + " starting step " + (currentStepIndex + 1) + "/" + steps.size() +
                ": " + currentStep.getDescription() + " (" + (currentStep.getDurationTicks() / 20) + "s)"
            );
        }

        // Decrement timer (called every 20 ticks, so subtract 20)
        stepTicksRemaining -= 20;

        // Check if step timer expired
        if (stepTicksRemaining <= 0) {
            // Cancel this step's orders
            cancelCurrentStepOrders();

            // Move to next step
            currentStepIndex++;
            stepInitialized = false;

            if (currentStepIndex >= steps.size()) {
                // Plan complete
                active = false;
                ACTIVE_PLANS.remove(clanName);
                IntelligentMobsMod.logger.info("DayPlan completed for " + clanName);
            }
        }
    }

    private void initializeStep(DayPlanStep step, World world) {
        for (DayPlanAction action : step.getActions()) {
            action.execute(clan, world);
        }
    }

    private void cancelCurrentStepOrders() {
        // Cancel all active orders for this clan
        List<Order> clanOrders = CommandOrder.ACTIVE_ORDERS.get(clanName);
        if (clanOrders != null && !clanOrders.isEmpty()) {
            for (Order order : clanOrders) {
                order.cancelOrder();
            }
            clanOrders.clear();
        }

        // Also clear any SingleBlockTasks for clan soldiers
        if (clan != null) {
            for (UUID soldierUUID : clan.getSoldiers()) {
                SingleBlockTask.removeTask(soldierUUID);
            }
        }
    }

    // Getters for debug display
    public int getCurrentStep() { return currentStepIndex; }
    public int getTotalSteps() { return steps.size(); }
    public int getTimeRemaining() { return stepTicksRemaining; }
    public boolean isActive() { return active; }

    public String getCurrentStepDescription() {
        if (currentStepIndex < steps.size()) {
            return steps.get(currentStepIndex).getDescription();
        }
        return "Complete";
    }

    // Static methods
    public static DayPlan getActivePlan(String clanName) {
        return ACTIVE_PLANS.get(clanName);
    }

    public static void updateAllPlans(World world) {
        // Iterate over a copy to allow removal during iteration
        for (DayPlan plan : new ArrayList<>(ACTIVE_PLANS.values())) {
            plan.update(world);
        }
    }

    public static void cancelPlan(String clanName, World world) {
        DayPlan plan = ACTIVE_PLANS.get(clanName);
        if (plan != null) {
            plan.cancel(world);
        }
    }

    /**
     * Create the default day plan:
     * Step 1: Gather wood (all soldiers, 90s) + Dig shaft (3 soldiers, 90s) simultaneously
     * Step 2: Return all soldiers to leader
     */
    /** Create and register the default day plan for a clan if one isn't already active. */
    public static void startDefaultPlan(Clan clan, World world) {
        if (ACTIVE_PLANS.containsKey(clan.getClanName())) return;
        DayPlan plan = createDefaultPlan(clan, world);
        plan.start(); // start() registers itself into ACTIVE_PLANS
    }

    public static DayPlan createDefaultPlan(Clan clan, World world) {
        DayPlan plan = new DayPlan(clan.getClanName(), clan);

        // Step 1: getwood + digshaft for 90 seconds (simultaneous)
        DayPlanStep gatherStep = new DayPlanStep("Gather wood + Dig shaft", 90 * 20);

        // Action: getwood with all available soldiers
        gatherStep.addAction(new DayPlanAction() {
            @Override
            public void execute(Clan clan, World world) {
                int totalSoldiers = clan.getSoldiers().size();
                // Reserve 3 for digshaft, rest do getwood
                int woodSoldiers = Math.max(1, totalSoldiers - 3);

                String orderID = clan.getClanName() + "_DayPlan_GetWood";
                GetWoodOrder woodOrder = new GetWoodOrder(orderID, clan, woodSoldiers);
                woodOrder.initializeOrder(world);

                if (!CommandOrder.ACTIVE_ORDERS.containsKey(clan.getClanName())) {
                    CommandOrder.ACTIVE_ORDERS.put(clan.getClanName(), new ArrayList<>());
                }
                CommandOrder.ACTIVE_ORDERS.get(clan.getClanName()).add(woodOrder);

                IntelligentMobsMod.logger.info("DayPlan: Started getwood with " + woodSoldiers + " soldiers");
            }

            @Override
            public String getDescription() { return "getwood"; }
        });

        // Action: digshaft with 3 soldiers at leader's position
        gatherStep.addAction(new DayPlanAction() {
            @Override
            public void execute(Clan clan, World world) {
                // Find leader for starting position
                EntityLeaderBase leader = findLeader(clan, world);
                if (leader == null) {
                    IntelligentMobsMod.logger.warn("DayPlan: Can't start digshaft - leader not found");
                    return;
                }

                BlockPos startPos = leader.getPosition();

                // Find 3 soldiers that aren't already assigned to getwood
                List<UUID> shaftSoldiers = new ArrayList<>();
                for (UUID soldierUUID : clan.getSoldiers()) {
                    if (shaftSoldiers.size() >= 3) break;
                    if (SingleBlockTask.getTaskForSoldier(soldierUUID) == null) {
                        // Verify entity exists
                        for (Entity entity : world.loadedEntityList) {
                            if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                                shaftSoldiers.add(soldierUUID);
                                break;
                            }
                        }
                    }
                }

                if (shaftSoldiers.isEmpty()) {
                    IntelligentMobsMod.logger.warn("DayPlan: No available soldiers for digshaft");
                    return;
                }

                // Pick a direction based on leader's facing (default north)
                EnumFacing direction = EnumFacing.NORTH;

                ShaftProject project = new ShaftProject(
                    world, clan, startPos, direction, 30, shaftSoldiers
                );

                for (UUID soldierUUID : shaftSoldiers) {
                    ShaftDigTask task = new ShaftDigTask(project.getProjectId(), soldierUUID);
                    SingleBlockTask.assignTask(soldierUUID, task);
                }

                IntelligentMobsMod.logger.info(
                    "DayPlan: Started digshaft with " + shaftSoldiers.size() +
                    " soldiers at " + startPos + " facing " + direction.getName()
                );
            }

            @Override
            public String getDescription() { return "digshaft (3 soldiers)"; }
        });

        plan.addStep(gatherStep);

        // Step 2: Return all soldiers (30 second timeout)
        DayPlanStep returnStep = new DayPlanStep("Return to leader", 30 * 20);
        returnStep.addAction(new DayPlanAction() {
            @Override
            public void execute(Clan clan, World world) {
                // Create return order for all soldiers
                List<Integer> allSoldierIDs = new ArrayList<>();
                for (UUID soldierUUID : clan.getSoldiers()) {
                    for (Entity entity : world.loadedEntityList) {
                        if (entity.getUniqueID().equals(soldierUUID) && entity instanceof EntitySoldierBase) {
                            allSoldierIDs.add(((EntitySoldierBase) entity).getSoldierID());
                            break;
                        }
                    }
                }

                if (!allSoldierIDs.isEmpty()) {
                    String orderID = clan.getClanName() + "_DayPlan_Return";
                    ReturnOrder returnOrder = new ReturnOrder(orderID, clan, allSoldierIDs);
                    returnOrder.initializeOrder(world);

                    if (!CommandOrder.ACTIVE_ORDERS.containsKey(clan.getClanName())) {
                        CommandOrder.ACTIVE_ORDERS.put(clan.getClanName(), new ArrayList<>());
                    }
                    CommandOrder.ACTIVE_ORDERS.get(clan.getClanName()).add(returnOrder);

                    IntelligentMobsMod.logger.info("DayPlan: Returning " + allSoldierIDs.size() + " soldiers to leader");
                }
            }

            @Override
            public String getDescription() { return "return all"; }
        });

        plan.addStep(returnStep);

        return plan;
    }

    private static EntityLeaderBase findLeader(Clan clan, World world) {
        for (Entity entity : world.loadedEntityList) {
            if (entity.getUniqueID().equals(clan.getLeaderUUID()) && entity instanceof EntityLeaderBase) {
                return (EntityLeaderBase) entity;
            }
        }
        return null;
    }

    /**
     * A single step in the day plan - contains actions and a duration
     */
    public static class DayPlanStep {
        private final String description;
        private final int durationTicks;
        private final List<DayPlanAction> actions;

        public DayPlanStep(String description, int durationTicks) {
            this.description = description;
            this.durationTicks = durationTicks;
            this.actions = new ArrayList<>();
        }

        public void addAction(DayPlanAction action) {
            actions.add(action);
        }

        public String getDescription() { return description; }
        public int getDurationTicks() { return durationTicks; }
        public List<DayPlanAction> getActions() { return actions; }
    }

    /**
     * A single action within a step - creates an order or task
     */
    public interface DayPlanAction {
        void execute(Clan clan, World world);
        String getDescription();
    }
}
