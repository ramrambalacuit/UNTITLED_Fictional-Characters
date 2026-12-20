package untitledfc.characters.spread;

import arc.Core;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.TextureRegion;
import arc.math.Mathf;
import arc.struct.IntSet;
import arc.util.Eachable;
import arc.util.Time;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.StatusEffects;
import mindustry.entities.Fires;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.bullet.FireBulletType;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.type.Category;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BuildVisibility;
import untitledfc.content.ModBlocks;

public class SpreadMainTreeBlock extends Block {
    private static final int[] dirX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] dirY = {-1, -1, -1, 0, 0, 1, 1, 1};

    public float baseSpreadInterval = 26f;
    public float damageInterval = 15f;
    public float neighborDamagePerSec = 70f;
    public float fireDamageMultiplier = 3f;

    public TextureRegion buttonIcon;
    public TextureRegion mainBranches;
    public TextureRegion heart1;
    public TextureRegion heart2;
    public TextureRegion cage;

    public SpreadMainTreeBlock(String name) {
        super(name);
        localizedName = "[#6b0b0b]SPREAD HEART[]";
        size = 2; // 2x2 solid core trunk
        health = 10000;
        solid = true;
        destructible = true;
        update = true;
        breakable = true;
        rebuildable = false;
        clipSize = 680f;
        hasShadow = false;
        drawTeamOverlay = false;
        category = Category.effect;
        buildVisibility = BuildVisibility.sandboxOnly;

        breakSound = Sounds.plantBreak;
        destroySound = Sounds.plantBreak;
        destroyEffect = SpreadTreeBlock.spreadBreakEffect;
        breakEffect = SpreadTreeBlock.spreadBreakEffect;
    }

    @Override
    public void load() {
        super.load();
        buttonIcon = findSprite("spread-main-icon");
        mainBranches = findSprite("spread-main-branches");
        heart1 = findSprite("spread-main-heart1");
        heart2 = findSprite("spread-main-heart2");
        cage = findSprite("spread-main-cage");

        if (buttonIcon.found()) {
            uiIcon = buttonIcon; // 736x796 menu button icon
        }
        if (region.found()) {
            fullIcon = region;   // 640x640 spread-main-tree hologram
        }
    }

    private TextureRegion findSprite(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid) {
        super.drawPlace(x, y, rotation, valid);
        // Show the 640x640 spread-main-tree hologram while placing!
        TextureRegion holo = region.found() ? region : mainBranches;
        if (holo.found()) {
            Draw.color(valid ? Color.white : Color.scarlet, 0.55f);
            Draw.rect(holo, x * Vars.tilesize + offset, y * Vars.tilesize + offset);
            Draw.color();
        }
    }

    @Override
    public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
        TextureRegion holo = region.found() ? region : mainBranches;
        if (holo.found()) {
            Draw.rect(holo, plan.drawx(), plan.drawy());
        } else {
            super.drawPlanRegion(plan, list);
        }
    }

    public class SpreadMainTreeBuild extends Building {
        private float floorTimer = 0f;
        private float treeTimer = 0f;
        private float damageTimer = 0f;
        private boolean tracked = false;
        private float randomAngle = 0f;
        private final IntSet hitIds = new IntSet();

        @Override
        public void created() {
            super.created();
            randomAngle = Mathf.random(360f);
        }

        @Override
        public void add() {
            super.add();
            if (team != SpreadSystem.SPREAD_TEAM) {
                changeTeam(SpreadSystem.SPREAD_TEAM);
            }
            if (!tracked) {
                tracked = true;
                SpreadSystem.mainTrees.add(this);
            }
            SpreadSystem.infectRadius(tile, 6);
        }

        @Override
        public void remove() {
            super.remove();
            if (tracked) {
                tracked = false;
                SpreadSystem.mainTrees.remove(this);
            }
        }

        @Override
        public void updateTile() {
            if (team != SpreadSystem.SPREAD_TEAM) {
                changeTeam(SpreadSystem.SPREAD_TEAM);
            }

            if (Fires.has(tile.x, tile.y)) {
                damage(Time.delta * 2.2f * fireDamageMultiplier);
                if (Mathf.chanceDelta(0.18)) {
                    SpreadTreeBlock.spreadBurnEffect.at(x + Mathf.range(8f), y + Mathf.range(8f));
                }
            }

            // Damages any non-SPREAD building touching the 2x2 Main Tree.
            damageTimer += delta();
            if (damageTimer >= damageInterval) {
                damageTimer -= damageInterval;
                float hitDamage = neighborDamagePerSec * (damageInterval / 60f);
                hitIds.clear();

                for (int dx = -1; dx <= 2; dx++) {
                    for (int dy = -1; dy <= 2; dy++) {
                        Tile near = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (near == null) continue;
                        Building other = near.build;
                        if (other != null && other != this && other.team != SpreadSystem.SPREAD_TEAM && other.isValid()) {
                            if (hitIds.add(other.id)) {
                                other.damage(hitDamage);
                            }
                        }
                    }
                }
            }

            int totalTrees = SpreadSystem.normalTrees.size + SpreadSystem.mainTrees.size * 10;
            float currentInterval = baseSpreadInterval * (1f + totalTrees / 90f);

            floorTimer += delta();
            if (floorTimer >= currentInterval) {
                floorTimer -= currentInterval;
                if (!Vars.net.client()) {
                    int dx = Mathf.random(-7, 7);
                    int dy = Mathf.random(-7, 7);
                    Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                    if (dest != null && SpreadSystem.canSpreadHere(dest)) {
                        SpreadSystem.infectTile(dest);
                    }
                }
            }

            treeTimer += delta();
            if (treeTimer >= currentInterval * 1.4f) {
                treeTimer -= currentInterval * 1.4f;
                if (!Vars.net.client() && SpreadSystem.normalTrees.size < SpreadSystem.MAX_NORMAL_TREES) {
                    int dx = Mathf.random(-9, 9);
                    int dy = Mathf.random(-9, 9);
                    if (Math.abs(dx) >= 6 || Math.abs(dy) >= 6) {
                        Tile dest = Vars.world.tile(tile.x + dx, tile.y + dy);
                        if (dest != null
                            && dest.block() == Blocks.air
                            && dest.floor() != null && dest.floor().placeableOn && !dest.isDeep()
                            && SpreadSystem.canSpreadHere(dest)
                            && SpreadSystem.isInfectedFloor(dest)
                            && SpreadSystem.isSpaceClearForNormalTree(dest, 6)) {
                            dest.setBlock(ModBlocks.spreadTree, SpreadSystem.SPREAD_TEAM);
                            SpreadTreeBlock.spreadGrowEffect.at(dest.worldx(), dest.worldy());
                        }
                    }
                }
            }
        }

        @Override
        public boolean collision(Bullet other) {
            boolean hit = super.collision(other);
            if (hit && other != null && isValid() && isFireBullet(other.type())) {
                float extra = other.damage() * other.type().buildingDamage(other) * (fireDamageMultiplier - 1f);
                damage(extra);
                SpreadTreeBlock.spreadBurnEffect.at(other.x, other.y);
            }
            return hit;
        }

        private boolean isFireBullet(BulletType type) {
            if (type == null) return false;
            return type instanceof FireBulletType
                || type.incendAmount > 0
                || type.status == StatusEffects.burning
                || type.status == StatusEffects.melting;
        }

        @Override
        public void draw() {
            TextureRegion canopy = mainBranches.found() ? mainBranches : region;

            Draw.z(Layer.blockOver);
            if (canopy.found()) {
                Draw.color(0f, 0f, 0f, 0.34f);
                Draw.rect(canopy, x - 9f, y - 9f, randomAngle);
                Draw.color();
            }

            // Branches high up so turrets can hide underneath.
            Draw.z(Layer.power + 3f);
            if (canopy.found()) {
                Draw.rect(canopy, x, y, randomAngle);
            }

            // Synced Heartbeat + faint echo pulse on beat!
            float beat = SpreadSystem.heartBeatAlpha;
            boolean useBeatFrame = beat > 0.45f;
            TextureRegion activeHeart = (useBeatFrame && heart2.found()) ? heart2 : heart1;

            if (activeHeart.found()) {
                Draw.z(Layer.power + 3.2f);

                // Faint heartbeat echo expanding slightly outward on the beat.
                if (beat > 0.05f) {
                    float echoScale = 1f + (1f - beat) * 0.25f;
                    Draw.color(1f, 0.2f, 0.2f, beat * 0.45f);
                    Draw.rect(activeHeart, x, y,
                        activeHeart.width * activeHeart.scl() * echoScale,
                        activeHeart.height * activeHeart.scl() * echoScale,
                        randomAngle);
                    Draw.color();
                }

                Draw.rect(activeHeart, x, y, randomAngle);
            }

            // Wooden root cage over the heart.
            if (cage.found()) {
                Draw.z(Layer.power + 3.4f);
                Draw.rect(cage, x, y, randomAngle);
            }

            Draw.reset();
        }
    }
}
