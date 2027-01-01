package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.util.io.Reads;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.graphics.Drawf;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatUnit;

import static mindustry.type.ItemStack.with;

public class PurifierDomeBlock extends Block {
    public static final int STATE_IDLE = 0;
    public static final int STATE_CHARGING = 1;
    public static final int STATE_ACTIVE = 2;
    public static final int STATE_OVERHEATED = 3;

    public float range = 18f * 8f;       // 18 tiles
    public float minSpacingTiles = 10f;  // Min 10 tiles between purifiers
    public float powerUsePerSec = 3f;
    public float chargeTimeSec = 1.6f;
    public float overheatCooldownSec = 20f;

    public TextureRegion baseRegion;
    public TextureRegion glowRegion;
    public TextureRegion topRegion;

    public PurifierDomeBlock(String name) {
        super(name);
        localizedName = "Purifier Dome";
        description = "Projects a dome that cures partial infections, destroys roots, and slows Nosoi units. Cannot heal health and can overheat. Boosted by liquid.";
        requirements(Category.effect, with(
            Items.copper, 70,
            Items.lead, 55,
            Items.graphite, 35,
            Items.silicon, 35
        ));

        size = 1;
        health = 480;
        solid = true;
        rotate = false;
        update = true;
        hasPower = true;
        hasLiquids = true;
        liquidCapacity = 20f;
        clipSize = range * 2.2f;

        consumePowerDynamic((Building b) -> ((PurifierBuild) b).usesPower() ? powerUsePerSec / 60f : 0f);
    }

    @Override
    public void load() {
        super.load();
        baseRegion = findSprite("purifier-dome-base");
        glowRegion = findSprite("purifier-dome-glow");
        topRegion = findSprite("purifier-dome-top");
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    @Override
    public void setStats() {
        super.setStats();
        stats.add(Stat.range, range / 8f, StatUnit.blocks);
    }

    @Override
    public void setBars() {
        super.setBars();
        addBar("heat", (PurifierBuild b) -> new Bar(
            () -> b.state == STATE_OVERHEATED ? "OVERHEATED" : "Heat",
            () -> b.state == STATE_OVERHEATED ? Pal.remove : Color.valueOf("7ec8ff"),
            () -> b.heat
        ));
    }

    @Override
    public boolean canPlaceOn(Tile tile, Team team, int rotation) {
        return super.canPlaceOn(tile, team, rotation) && SpreadSystem.isPurifierSpaceClear(tile, minSpacingTiles);
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        super.drawPlace(x, y, rotation, valid);
        Lines.stroke(1.5f);
        Draw.color(valid ? Color.valueOf("9be2ff") : Pal.remove);
        Lines.circle(x * 8f + offset, y * 8f + offset, range);
        Draw.reset();
    }

    public class PurifierBuild extends Building {
        public int state = STATE_IDLE;
        public float charge = 0f;
        public float heat = 0f;
        public float overheatTimer = 0f;
        public float lastLoad = 0f;
        private float scanTimer = 0f;

        public boolean usesPower() {
            return state == STATE_CHARGING || state == STATE_ACTIVE;
        }

        public boolean isActiveDome() {
            return state == STATE_ACTIVE && efficiency > 0.05f;
        }

        // Only Water and Cryofluid can be piped in as boosters.
        @Override
        public boolean acceptLiquid(Building source, Liquid liquid) {
            return (liquid == Liquids.water || liquid == Liquids.cryofluid)
                && (liquids.currentAmount() < 0.2f || liquids.current() == liquid);
        }

        // Show the dome range when hovering/selecting, like Menders!
        @Override
        public void drawSelect() {
            Drawf.dashCircle(x, y, range, Color.valueOf("9be2ff"));
        }

        @Override
        public void add() {
            super.add();
            SpreadSystem.registerPurifier(this);
        }

        @Override
        public void remove() {
            super.remove();
            SpreadSystem.unregisterPurifier(this);
        }

        @Override
        public void updateTile() {
            float dtSec = delta() / 60f;
            boolean hasLiquid = liquids.currentAmount() > 0.1f;
            // Water = 1.35x, Cryofluid = 1.7x boost
            float liquidBoost = !hasLiquid ? 1.0f : (liquids.current() == Liquids.cryofluid ? 1.7f : 1.35f);

            if (state == STATE_OVERHEATED) {
                overheatTimer -= dtSec;
                heat = Mathf.clamp(overheatTimer / overheatCooldownSec, 0f, 1f);
                if (overheatTimer <= 0f) {
                    heat = 0f;
                    charge = 0f;
                    state = STATE_IDLE;
                }
                return;
            }

            // Scan every 30 ticks!
            scanTimer += delta();
            if (scanTimer >= 30f) {
                scanTimer -= 30f;
                lastLoad = SpreadSystem.scanInfectionLoad(x, y, range);

                if (lastLoad <= 0f) {
                    state = STATE_IDLE;
                    charge = Math.max(0f, charge - 0.35f);
                } else if (state == STATE_IDLE) {
                    state = STATE_CHARGING;
                }

                if (isActiveDome() && !Vars.net.client()) {
                    SpreadSystem.applyPurifierScanEffects(x, y, range, 0.5f * liquidBoost);
                }
            }

            if (state == STATE_IDLE) {
                heat = Math.max(0f, heat - dtSec * 0.12f * liquidBoost);
                return;
            }

            if (power != null && power.status < 0.05f) {
                charge = Math.max(0f, charge - dtSec * 0.5f);
                if (state == STATE_ACTIVE) state = STATE_CHARGING;
                return;
            }

            if (state == STATE_CHARGING) {
                charge += (dtSec / chargeTimeSec) * power.status * liquidBoost;
                if (charge >= 1f) {
                    charge = 1f;
                    state = STATE_ACTIVE;
                }
            } else if (state == STATE_ACTIVE) {
                // Consume small liquid when boosting
                if (hasLiquid) liquids.remove(liquids.current(), dtSec * 2.5f);

                // ~12s active at normal load; big clusters overheat faster; liquid cools slightly!
                float heatRate = (0.045f + lastLoad * 0.0042f) / liquidBoost;
                heat += heatRate * dtSec;

                if (heat >= 1f) {
                    heat = 1f;
                    overheatTimer = overheatCooldownSec;
                    state = STATE_OVERHEATED;
                }
            }
        }

        @Override
        public void draw() {
            Draw.z(Layer.block);
            if (baseRegion.found()) Draw.rect(baseRegion, x, y);
            else if (region.found()) Draw.rect(region, x, y);

            // Inner whitish-blue glow when Active, orange-red when Overheated!
            if (glowRegion.found()) {
                Draw.z(Layer.block + 0.05f);
                if (state == STATE_OVERHEATED) Draw.color(1f, 0.35f, 0.15f, 0.85f);
                else if (state == STATE_ACTIVE) Draw.color(0.76f, 0.93f, 1f, 0.92f);
                else if (state == STATE_CHARGING) Draw.color(0.45f, 0.72f, 0.9f, charge * 0.7f);
                else Draw.color(0.25f, 0.32f, 0.4f, 0.3f);
                Draw.rect(glowRegion, x, y);
            }

            if (topRegion.found()) {
                Draw.z(Layer.block + 0.1f);
                Draw.color(Color.white);
                Draw.rect(topRegion, x, y);
            }

            if (state == STATE_ACTIVE || state == STATE_CHARGING || state == STATE_OVERHEATED) {
                Draw.z(Layer.shields);
                Lines.stroke(state == STATE_ACTIVE ? 1.8f : 1.0f);
                if (state == STATE_OVERHEATED) Draw.color(1f, 0.35f, 0.15f, 0.45f);
                else if (state == STATE_ACTIVE) Draw.color(0.78f, 0.95f, 1f, 0.65f);
                else Draw.color(0.55f, 0.82f, 1f, 0.35f * charge);
                Lines.circle(x, y, range);
            }
            Draw.reset();
        }

        @Override
        public void write(Writes write) {
            super.write(write);
            write.b(state);
            write.f(charge);
            write.f(heat);
            write.f(overheatTimer);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            state = read.b();
            charge = read.f();
            heat = read.f();
            overheatTimer = read.f();
        }
    }
}
