package untitledfc.characters.spread;

import arc.graphics.Color;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.MapObjectives;
import mindustry.game.MapObjectives.MapObjective;
import mindustry.game.MapObjectives.ObjectiveMarker;
import mindustry.game.MapObjectives.PointMarker;
import mindustry.gen.Call;
import untitledfc.characters.spread.DormantSeedBlock.DormantSeedBuild;
import untitledfc.characters.spread.SpreadMainTreeBlock.SpreadMainTreeBuild;

public class NosoiObjectives {
    private static boolean registered = false;
    private static boolean awakened = false;
    private static boolean hadActiveThreat = false;
    private static DestroyMainTreesObjective activeObjective;

    public static void init() {
        if (!registered) {
            registered = true;
            MapObjectives.registerObjective(DestroyMainTreesObjective::new);
        }
    }

    public static void reset() {
        awakened = false;
        hadActiveThreat = false;
        activeObjective = null;
    }

    public static boolean isAwakened() {
        return awakened;
    }

    public static boolean hasAnyNosoiLeft() {
        return !SpreadSystem.mainTrees.isEmpty()
            || !SpreadSystem.dormantSeeds.isEmpty()
            || !SpreadSystem.normalTrees.isEmpty()
            || !SpreadSystem.husks.isEmpty()
            || SpreadSystem.getSpreadLevel() > 0f;
    }

    public static String getLiveDebugText() {
        return "[Nosoi] awakened=" + awakened + " threat=" + hadActiveThreat
            + "\nhearts=" + SpreadSystem.mainTrees.size
            + " seeds=" + SpreadSystem.dormantSeeds.size
            + " trees=" + SpreadSystem.normalTrees.size
            + " husks=" + SpreadSystem.husks.size
            + "\nspread=" + Math.round(SpreadSystem.getSpreadLevel() * 100f) + "%"
            + (SpreadSystem.dormantSeeds.isEmpty() ? "" : " hatch=" + SpreadSystem.fmtTime(SpreadSystem.minSeedCountdown()));
    }

    public static void ensureObjective() {
        if (Vars.state == null || Vars.state.rules == null) return;
        if (!hasAnyNosoiLeft()) return;

        awakened = true;
        if (!SpreadSystem.mainTrees.isEmpty() || !SpreadSystem.dormantSeeds.isEmpty()) {
            hadActiveThreat = true;
        }

        boolean rulesChanged = false;
        if (Vars.state.rules.attackMode) { Vars.state.rules.attackMode = false; rulesChanged = true; }
        if (Vars.state.rules.waves) { Vars.state.rules.waves = false; rulesChanged = true; }
        if (Vars.state.rules.waveTimer) { Vars.state.rules.waveTimer = false; rulesChanged = true; }
        if (Vars.state.rules.winWave != 0) { Vars.state.rules.winWave = 0; rulesChanged = true; }

        if (activeObjective == null && !Vars.net.client()) {
            for (MapObjective obj : Vars.state.rules.objectives) {
                if (obj instanceof DestroyMainTreesObjective d) {
                    activeObjective = d;
                    break;
                }
            }
            if (activeObjective == null) {
                activeObjective = new DestroyMainTreesObjective();
                Vars.state.rules.objectives.add(activeObjective);
                rulesChanged = true;
            }
        }
        if (rulesChanged && Vars.net.server()) {
            Call.setRules(Vars.state.rules);
        }
    }

    public static void markAwakened() {
        hadActiveThreat = true;
        if (Vars.state != null && Vars.state.rules != null) {
            Vars.state.rules.objectiveFlags.add("nosoi-awakened");
        }
        ensureObjective();
    }

    public static void updateWinLose() {
        if (Vars.net.client() || Vars.state.isEditor() || !Vars.state.rules.canGameOver || Vars.state.gameOver) return;
        if (!awakened || !hadActiveThreat) return;

        if (!hasAnyNosoiLeft()) {
            Log.info("[Nosoi] Win branch triggered -> winner: @", Vars.state.rules.defaultTeam);
            Vars.state.gameOver = true;
            Call.announce("[#7ee07e]NOSOI DEFEATED - YOU WIN!");
            Call.gameOver(Vars.state.rules.defaultTeam);
            return;
        }

        boolean noCores = Vars.state.teams.playerCores().isEmpty();
        if (noCores) {
            Log.info("[Nosoi] Lose branch triggered (no player cores) -> winner: @", Vars.state.rules.waveTeam);
            Vars.state.gameOver = true;
            Call.announce("[scarlet]Nosoi has consumed the world");
            Call.gameOver(Vars.state.rules.waveTeam);
        }
    }

    public static class DestroyMainTreesObjective extends MapObjective {
        public DestroyMainTreesObjective() {}

        @Override
        public boolean update() {
            Seq<ObjectiveMarker> pts = new Seq<>();
            for (int i = 0; i < SpreadSystem.mainTrees.size; i++) {
                SpreadMainTreeBuild m = SpreadSystem.mainTrees.get(i);
                if (m != null && m.isValid()) {
                    PointMarker pm = new PointMarker((int) m.x, (int) m.y, Color.valueOf("b82222"));
                    pm.world = 1; pm.minimap = 1; pm.radius = 4f;
                    pts.add(pm);
                }
            }
            for (int i = 0; i < SpreadSystem.dormantSeeds.size; i++) {
                DormantSeedBuild d = SpreadSystem.dormantSeeds.get(i);
                if (d != null && d.isValid()) {
                    PointMarker pm = new PointMarker((int) d.x, (int) d.y, Color.valueOf("6b0b0b"));
                    pm.world = 1; pm.minimap = 1; pm.radius = 4f;
                    pts.add(pm);
                }
            }
            markers = pts.toArray(ObjectiveMarker.class);

            return hadActiveThreat && !hasAnyNosoiLeft();
        }

        @Override
        public String text() {
            int hearts = SpreadSystem.mainTrees.size;
            int seeds = SpreadSystem.dormantSeeds.size;
            if (hearts == 0 && seeds > 0) {
                return "Nosoi Seed hatches in " + SpreadSystem.fmtTime(SpreadSystem.minSeedCountdown());
            }
            if (hearts + seeds > 0) {
                return "Destroy the Nosoi Hearts (" + (hearts + seeds) + " left)";
            }
            return "Cleanse remaining Nosoi trees, husks & roots";
        }
    }
}