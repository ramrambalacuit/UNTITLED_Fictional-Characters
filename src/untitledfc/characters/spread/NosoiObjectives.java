package untitledfc.characters.spread;

import arc.graphics.Color;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.game.MapObjectives;
import mindustry.game.MapObjectives.MapObjective;
import mindustry.game.MapObjectives.ObjectiveMarker;
import mindustry.game.MapObjectives.PointMarker;
import mindustry.gen.Call;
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
            if (activeObjective == null && !Vars.net.client()) {
                activeObjective = new DestroyMainTreesObjective();
                Vars.state.rules.objectives.add(activeObjective);
            }
        }
    }

    public static void updateWinLose() {
        if (Vars.net.client() || Vars.state.isEditor() || !Vars.state.rules.canGameOver || Vars.state.gameOver) return;

        // Win: Nosoi woke up, and all Main Trees + Dormant Seeds are destroyed!
        if (awakened && SpreadSystem.mainTrees.isEmpty() && SpreadSystem.dormantSeeds.isEmpty()) {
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
            markers = pts.toArray(ObjectiveMarker.class);

            return awakened && SpreadSystem.mainTrees.isEmpty() && SpreadSystem.dormantSeeds.isEmpty();
        }

        @Override
        public String text() {
            int left = SpreadSystem.mainTrees.size + SpreadSystem.dormantSeeds.size;
            return "Destroy the Nosoi Hearts (" + left + " left)";
        }
    }
}
