package untitledfc.characters.spread;

import arc.Events;
import arc.graphics.Color;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.game.EventType.GameOverEvent;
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

    private static String pendingSource = "";
    public static String lastGameOverDebug = "";

    public static void init() {
        if (!registered) {
            registered = true;
            MapObjectives.registerObjective(DestroyMainTreesObjective::new);
            Events.on(GameOverEvent.class, e -> {
                String src = !pendingSource.isEmpty() ? pendingSource : "VANILLA Logic.checkGameState";
                int cores = Vars.state != null && Vars.state.teams != null ? Vars.state.teams.playerCores().size : -1;
                String rInfo = Vars.state != null && Vars.state.rules != null
                    ? ("atk=" + Vars.state.rules.attackMode + " wv=" + Vars.state.rules.waves
                        + " tmr=" + Vars.state.rules.waveTimer + " winWv=" + Vars.state.rules.winWave
                        + " pvp=" + Vars.state.rules.pvp + " w=" + Vars.state.wave)
                    : "rules=null";
                int sp = Mathf.round(SpreadSystem.getSpreadLevel() * 100f);
                lastGameOverDebug = src + " -> " + e.winner + " | cores=" + cores
                    + " M=" + SpreadSystem.mainTrees.size + " S=" + SpreadSystem.dormantSeeds.size
                    + " T=" + SpreadSystem.normalTrees.size + " H=" + SpreadSystem.husks.size
                    + " R=" + sp + "% | " + rInfo;
                Log.info("[Nosoi-GameOver] @", lastGameOverDebug);
                pendingSource = "";
            });
        }
    }

    public static void reset() {
        awakened = false;
        hadActiveThreat = false;
        activeObjective = null;
        pendingSource = "";
        lastGameOverDebug = "";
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
        if (!lastGameOverDebug.isEmpty()) {
            return "[scarlet]GAMEOVER DBG: [yellow]" + lastGameOverDebug;
        }
        int cores = Vars.state != null && Vars.state.teams != null ? Vars.state.teams.playerCores().size : -1;
        int sp = Mathf.round(SpreadSystem.getSpreadLevel() * 100f);
        String rInfo = Vars.state != null && Vars.state.rules != null
            ? ("atk=" + Vars.state.rules.attackMode + " wv=" + Vars.state.rules.waves
                + " tmr=" + Vars.state.rules.waveTimer + " winWv=" + Vars.state.rules.winWave)
            : "";
        return "[lightgray][Nosoi DBG] awake=" + awakened + " threat=" + hadActiveThreat
            + " | cores=" + cores + " M=" + SpreadSystem.mainTrees.size
            + " S=" + SpreadSystem.dormantSeeds.size + " T=" + SpreadSystem.normalTrees.size
            + " H=" + SpreadSystem.husks.size + " R=" + sp + "% | " + rInfo;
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
            pendingSource = "NOSOI WIN";
            Vars.state.gameOver = true;
            Call.announce("[#7ee07e]NOSOI DEFEATED - YOU WIN!");
            Call.gameOver(Vars.state.rules.defaultTeam);
            return;
        }

        boolean noCores = Vars.state.teams.playerCores().isEmpty();
        float spreadLevel = SpreadSystem.getSpreadLevel();
        if (noCores || spreadLevel >= 1f) {
            Log.info("[Nosoi] Lose branch triggered (noCores=@, spreadLevel=@, main=@, trees=@, husks=@) -> winner: @",
                noCores, spreadLevel, SpreadSystem.mainTrees.size, SpreadSystem.normalTrees.size,
                SpreadSystem.husks.size, Vars.state.rules.waveTeam);
            pendingSource = "NOSOI LOSE (noCores=" + noCores + ", R=" + Mathf.round(spreadLevel * 100f) + "%)";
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