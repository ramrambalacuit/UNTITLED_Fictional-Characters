package untitledfc.characters.spread;

import arc.graphics.Color;
import arc.struct.Seq;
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
    private static DestroyMainTreesObjective activeObjective;

    public static void init() {
        if (!registered) {
            registered = true;
            MapObjectives.registerObjective(DestroyMainTreesObjective::new);
        }
    }

    public static void reset() {
        awakened = false;
        activeObjective = null;
    }

    public static boolean isAwakened() {
        return awakened;
    }

    public static void markAwakened() {
        if (awakened) return;
        awakened = true;
        if (Vars.state != null && Vars.state.rules != null) {
            Vars.state.rules.objectiveFlags.add("nosoi-awakened");
        }
        ensureObjective();
    }

    // Objective is shown as soon as a Nosoi Seed exists (countdown), not only after it hatches.
    public static void ensureObjective() {
        if (Vars.state != null && Vars.state.rules != null && activeObjective == null && !Vars.net.client()) {
            // Reuse the one from a loaded save instead of adding a duplicate
            for (MapObjective o : Vars.state.rules.objectives) {
                if (o instanceof DestroyMainTreesObjective d) { activeObjective = d; return; }
            }
            activeObjective = new DestroyMainTreesObjective();
            Vars.state.rules.objectives.add(activeObjective);
            if (Vars.net.server()) Call.setRules(Vars.state.rules); // show it to multiplayer clients too
        }
    }

    // Nosoi is only beaten when no Heart, Seed or tree (which can evolve into a new Heart) is left.
    private static boolean isBeaten() {
        return awakened && SpreadSystem.mainTrees.isEmpty() && SpreadSystem.dormantSeeds.isEmpty() && SpreadSystem.normalTrees.isEmpty();
    }

    public static void updateWinLose() {
        // Vanilla "survive N waves" win must not end the game while Nosoi is alive!
        if (!Vars.net.client() && Vars.state.rules.winWave > 0
            && (!SpreadSystem.mainTrees.isEmpty() || !SpreadSystem.dormantSeeds.isEmpty() || !SpreadSystem.normalTrees.isEmpty())) {
            Vars.state.rules.winWave = 0;
            if (Vars.net.server()) Call.setRules(Vars.state.rules);
        }
        // Nothing to win/lose unless Nosoi is actually in this game (no core + no Nosoi must NOT end the game!)
        if (!awakened && SpreadSystem.dormantSeeds.isEmpty()) return;
        if (Vars.net.client() || Vars.state.isEditor() || !Vars.state.rules.canGameOver || Vars.state.gameOver) return;

        // Win: Nosoi woke up, and all Main Trees + Dormant Seeds + trees are destroyed!
        if (isBeaten()) {
            Call.gameOver(Vars.state.rules.defaultTeam);
            return;
        }

        // Lose: Spread reaches 100% cap OR all player cores fall!
        if (Vars.state.teams.playerCores().isEmpty() || SpreadSystem.getSpreadLevel() >= 1f) {
            Call.gameOver(Vars.state.rules.waveTeam);
        }
    }

    public static class DestroyMainTreesObjective extends MapObjective {
        public DestroyMainTreesObjective() {
        }

        @Override
        public boolean update() {
            // Keep world + minimap PointMarkers synced to active Main Heart Trees.
            Seq<ObjectiveMarker> pts = new Seq<>();
            for (int i = 0; i < SpreadSystem.mainTrees.size; i++) {
                SpreadMainTreeBuild m = SpreadSystem.mainTrees.get(i);
                if (m != null && m.isValid()) {
                    PointMarker pm = new PointMarker((int) m.x, (int) m.y, Color.valueOf("b82222"));
                    pm.world = 1;
                    pm.minimap = 1;
                    pm.radius = 4f;
                    pts.add(pm);
                }
            }
            for (int i = 0; i < SpreadSystem.dormantSeeds.size; i++) {
                DormantSeedBuild d = SpreadSystem.dormantSeeds.get(i);
                if (d != null && d.isValid()) {
                    PointMarker pm = new PointMarker((int) d.x, (int) d.y, Color.valueOf("b82222"));
                    pm.world = 1;
                    pm.minimap = 1;
                    pm.radius = 4f;
                    pts.add(pm);
                }
            }
            markers = pts.toArray(ObjectiveMarker.class);

            return isBeaten();
        }

        @Override
        public String text() {
            if (SpreadSystem.mainTrees.isEmpty() && !SpreadSystem.dormantSeeds.isEmpty()) {
                float min = Float.MAX_VALUE;
                for (int i = 0; i < SpreadSystem.dormantSeeds.size; i++) {
                    DormantSeedBuild d = SpreadSystem.dormantSeeds.get(i);
                    if (d != null) min = Math.min(min, d.countdown);
                }
                int s = Math.max(0, (int) Math.ceil(min));
                return "A Nosoi Seed is stirring... it hatches in " + (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
            }
            if (SpreadSystem.mainTrees.isEmpty() && !SpreadSystem.normalTrees.isEmpty()) {
                return "Destroy every remaining Nosoi tree (" + SpreadSystem.normalTrees.size + " left)";
            }
            int left = SpreadSystem.mainTrees.size + SpreadSystem.dormantSeeds.size;
            return "Destroy the Nosoi Hearts (" + left + " left)";
        }
    }
}
