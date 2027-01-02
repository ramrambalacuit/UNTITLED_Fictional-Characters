package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.Time;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Planets;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class DormantSeedBlock extends Block {
    public TextureRegion heartGlow;

    public DormantSeedBlock(String name) {
        super(name);
        size = 3;
        health = 999999;
        update = true;
        solid = true;
        destructible = false;
        targetable = false;
        breakable = false;
        rebuildable = false;
        hasShadow = false;
        underBullets = false;
        inEditor = true;
        category = Category.defense;
        buildVisibility = BuildVisibility.sandboxOnly;
        shownPlanets.addAll(Planets.serpulo, Planets.erekir);
    }

    public DormantSeedBlock() {
        this("dormant-seed");
    }

    @Override
    public void load() {
        super.load();
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-seed");
        if (!r.found()) r = Core.atlas.find("seed");
        if (r.found()) {
            region = r;
            uiIcon = r;
            fullIcon = r;
        }
        TextureRegion hg = Core.atlas.find("untitled-fictional-characters-spread-heart");
        heartGlow = hg.found() ? hg : Core.atlas.find("spread-heart");
    }

    public class DormantSeedBuild extends Building {
        public float countdown = 2700f;
        public boolean hatched = false;

        @Override
        public void created() {
            super.created();
            SpreadSystem.ensureSpreadTeam(this);
            SpreadSystem.registerDormantSeed(this);
            NosoiObjectives.ensureObjective();
        }

        @Override
        public void onRemoved() {
            super.onRemoved();
            SpreadSystem.unregisterDormantSeed(this);
        }

        @Override
        public boolean canPickup() { return false; }

        @Override
        public void damage(float amount) {}

        @Override
        public void updateTile() {
            SpreadSystem.ensureSpreadTeam(this);
            SpreadSystem.registerDormantSeed(this);
            health = maxHealth;

            countdown -= Time.delta / 60f;
            if (countdown <= 0f) {
                if (!hatched) {
                    hatched = true;
                    SpreadSystem.triggerHatchEntrance();
                }
                if (!Vars.net.client()) {
                    tile.setNet(ModBlocks.spreadMainTree, SpreadSystem.SPREAD_TEAM, 0);
                    SpreadSystem.playSpawnFeedback(tile, true);
                }
            }
        }

        @Override
        public void draw() {
            float beat = 1f + Mathf.absin(Time.time, 22f, 0.045f);
            float sz = size * 8f * 1.1f * beat;
            if (region != null && region.found()) {
                Draw.z(Layer.block - 1f);
                Draw.color(0f, 0f, 0f, 0.28f);
                Draw.rect(region, x, y, sz, sz);
            }
            Draw.z(Layer.block);
            Draw.color(Color.white);
            if (region != null && region.found()) {
                Draw.rect(region, x, y, sz, sz);
            } else {
                Draw.color(Color.valueOf("4a0606"));
                Fill.circle(x, y, sz * 0.45f);
            }

            if (heartGlow != null && heartGlow.found()) {
                float pulse = 0.25f + Mathf.absin(Time.time, 18f, 0.45f);
                Draw.z(Layer.blockOver + 0.05f);
                Draw.color(0.8f, 0.05f, 0.05f, pulse);
                Draw.rect(heartGlow, x, y, sz * 0.55f, sz * 0.55f);
            }
            Draw.reset();
        }

        @Override
        public void drawSelect() {
            super.drawSelect();
            Drawf.circles(x, y, 22f, Color.valueOf("b82222"));
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.f(countdown);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            countdown = read.f();
        }
    }
}
