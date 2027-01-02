package untitledfc.characters.spread;

import arc.Core;
import arc.audio.Sound;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.bullet.ArtilleryBulletType;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.pattern.ShootSpread;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.StatusEffect;
import mindustry.ui.Bar;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatValues;

import static mindustry.type.ItemStack.with;

public class FireTurrets {
    public static ItemTurret morningStar;
    public static ItemTurret conflagration;

    public static TextureRegion fireBombRegion;
    public static TextureRegion fireExplosionRegion;

    public static Sound morningStarShoot;
    public static Sound conflagStart;
    public static Sound conflagLoop;

    // Shared realistic fire burst & ember effects for both turrets
    public static final Effect realisticFireExplosion = new Effect(38f, 96f, e -> {
        float t = e.fin();
        // Scales up fast (0..0.32), then shrinks down and disappears!
        float lifeScale = t < 0.32f ? (t / 0.32f) : Mathf.clamp(1f - (t - 0.32f) / 0.68f, 0f, 1f);
        float sizeVariation = Mathf.randomSeed(e.id + 3L, 0.72f, 1.32f);
        float dir8 = Mathf.randomSeed(e.id + 7L, 0, 7) * 45f;

        if (fireExplosionRegion != null && fireExplosionRegion.found()) {
            Draw.z(Layer.effect);
            Draw.color(1f, 0.85f, 0.6f, lifeScale * 0.92f);
            float sz = 44f * sizeVariation * lifeScale;
            Draw.rect(fireExplosionRegion, e.x, e.y, sz, sz, dir8);
        }

        // Layered realistic soot smoke + fire embers
        Draw.color(Color.valueOf("2b2726"), lifeScale * 0.55f);
        Angles.randLenVectors(e.id + 11L, 6, 4f + t * 24f * sizeVariation, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 6.5f);
        });

        Draw.color(Color.valueOf("ffe394"), Color.valueOf("d6331f"), t);
        Angles.randLenVectors(e.id + 19L, 8, 3f + t * 28f * sizeVariation, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 3.4f);
        });
        Draw.reset();
    });

    // Conflagration flame particle: starts blue at nozzle -> yellow/orange -> gray-black smoke at tip!
    public static final Effect conflagFlameEffect = new Effect(34f, 120f, e -> {
        float t = e.fin();
        Color col = Tmp.c1;
        if (t < 0.16f) {
            col.set(Color.valueOf("5cb3ff")).lerp(Color.valueOf("fff099"), t / 0.16f);
        } else if (t < 0.68f) {
            col.set(Color.valueOf("ffd25a")).lerp(Color.valueOf("e34218"), (t - 0.16f) / 0.52f);
        } else {
            col.set(Color.valueOf("66281c")).lerp(Color.valueOf("333336"), (t - 0.68f) / 0.32f);
        }

        float rad = t < 0.25f ? (2.2f + t * 14f) : Mathf.lerp(5.7f, 1.4f, (t - 0.25f) / 0.75f);
        Draw.color(col, Mathf.clamp(1.1f - t, 0.1f, 0.9f));
        Angles.randLenVectors(e.id, 3, 2f + t * 14f, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, rad);
        });
    });

    public static void load() {
        morningStarShoot = loadSoundSafe("morningStar-shoot");
        conflagStart = loadSoundSafe("conflagration-flameStart");
        conflagLoop = loadSoundSafe("conflagration-flameLoop");

        morningStar = new MorningStarTurret("morning-star");
        conflagration = new ConflagrationTurret("conflagration");
    }

    private static Sound loadSoundSafe(String name) {
        try {
            if (Vars.tree.resolve("sounds/" + name + ".ogg").exists()) return Vars.tree.loadSound(name);
        } catch (Throwable err) {
            Log.err("Failed to load fire turret sound: " + name, err);
        }
        return null;
    }

    private static TextureRegion findTex(String shortName) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + shortName);
        return r.found() ? r : Core.atlas.find(shortName);
    }

    public static class MorningStarTurret extends ItemTurret {
        public TextureRegion heatSprite;
        public TextureRegion baseRegion;

        public MorningStarTurret(String name) {
            super(name);
            localizedName = "Morning Star";
            description = "Fires heavy incendiary shells straight out of its central mortar over long range, bursting into scorching fire patches on impact. Needs copper casings to chamber each shell, plus power and water or cryofluid.";
            requirements(Category.turret, with(
                Items.copper, 95,
                Items.lead, 70,
                Items.graphite, 45,
                Items.metaglass, 35
            ));

            size = 2;
            health = 1350;
            range = 18f * 8f; // 576 px = 18 tiles
            reload = 95f;
            inaccuracy = 18f;  // Wide bad accuracy scatter
            shootY = 0f;       // Fires straight out of the middle!
            recoil = 0f;       // Uses shrink recoil instead of kick-back
            rotateSpeed = 4.2f;
            shootCone = 30f;
            hasPower = true;
            hasLiquids = true;
            liquidCapacity = 24f;
            shoot = new ShootSpread(3, 10f);
            shootSound = Sounds.none;

            consumePower(1.5f);
            consumeCoolant(0.2f);

            ammo(
                Items.coal, makeShell(45f, 36f, 2, 1f, StatusEffects.burning, Color.valueOf("ffb85c"), Color.valueOf("c93818")),
                Items.pyratite, makeShell(75f, 46f, 3, 1.15f, StatusEffects.melting, Color.valueOf("ffe394"), Color.valueOf("ff6b2b")),
                Items.blastCompound, makeShell(115f, 58f, 4, 1.25f, StatusEffects.blasted, Color.valueOf("ff9a66"), Color.valueOf("8f1a14"))
            );
        }

        private ArtilleryBulletType makeShell(float dmg, float splash, int mult, float reloadMult, StatusEffect st, Color front, Color back) {
            return new ArtilleryBulletType(2.9f, dmg) {{
                ammoMultiplier = mult;
                reloadMultiplier = reloadMult;
                splashDamage = dmg * 0.85f;
                splashDamageRadius = splash;
                lifetime = 72f;
                width = 14f;
                height = 14f;
                status = st;
                statusDuration = 60f * 7f;
                makeFire = true;
                incendAmount = 3;
                incendChance = 0.85f;
                incendSpread = 10f;
                frontColor = front;
                backColor = back;
                hitEffect = realisticFireExplosion;
                despawnEffect = realisticFireExplosion;
                trailEffect = Fx.fireSmoke;
                trailInterval = 4f;
            }

                @Override
                public void draw(Bullet b) {
                    if (fireBombRegion != null && fireBombRegion.found()) {
                        float spinSpeed = Mathf.randomSeed(b.id + 5L, 4f, 11f) * (b.id % 2 == 0 ? 1f : -1f);
                        float scl = 0.55f + 0.35f * Mathf.sin(b.fin() * Mathf.pi);
                        Draw.z(Layer.bullet);
                        Draw.color(Color.white);
                        Draw.rect(fireBombRegion, b.x, b.y,
                            fireBombRegion.width * fireBombRegion.scl() * scl,
                            fireBombRegion.height * fireBombRegion.scl() * scl,
                            Time.time * spinSpeed + b.id * 37f);
                        Draw.reset();
                    } else {
                        super.draw(b);
                    }
                }
            };
        }

        @Override
        public void load() {
            super.load();
            TextureRegion body = findTex("morningStar");
            if (body.found()) {
                region = body;
                uiIcon = body;
                fullIcon = body;
            }
            baseRegion = Core.atlas.find(name + "-base");
            if (!baseRegion.found()) baseRegion = Core.atlas.find("block-" + size);
            heatSprite = findTex("morningStar-heat");
            fireBombRegion = findTex("fire-bomb");
            fireExplosionRegion = findTex("fire-explosion");
        }

        @Override
        public void setStats() {
            super.setStats();
            stats.add(Stat.input, StatValues.items(false, with(Items.copper, 1)));
        }

        @Override
        public void setBars() {
            super.setBars();
            addBar("casing", (MorningStarBuild b) -> new Bar(
                () -> "Shell Casings",
                () -> Pal.items,
                () -> (float) b.items.get(Items.copper) / itemCapacity
            ));
        }

        public class MorningStarBuild extends ItemTurretBuild {
            private float shrinkAmt = 0f;

            @Override
            public boolean acceptItem(Building source, Item item) {
                if (item == Items.copper) return items.get(Items.copper) < itemCapacity;
                return super.acceptItem(source, item);
            }

            @Override
            public boolean acceptLiquid(Building source, Liquid liquid) {
                return liquid == Liquids.water || liquid == Liquids.cryofluid;
            }

            @Override
            public boolean hasAmmo() {
                return super.hasAmmo() && items.get(Items.copper) >= 1;
            }

            @Override
            public BulletType useAmmo() {
                items.remove(Items.copper, 1);
                return super.useAmmo();
            }

            @Override
            protected void shoot(BulletType type) {
                super.shoot(type);
                shrinkAmt = 1f;
                if (!Vars.headless) {
                    if (morningStarShoot != null) morningStarShoot.at(x, y);
                }
            }

            @Override
            public void updateTile() {
                super.updateTile();
                if (shrinkAmt > 0f) shrinkAmt = Math.max(0f, shrinkAmt - delta() / 16f);
            }

            @Override
            public void draw() {
                if (baseRegion.found()) {
                    Draw.z(Layer.turret - 0.05f);
                    Draw.rect(baseRegion, x, y);
                }

                float shrinkScale = 1f - shrinkAmt * 0.15f; // Shrinks down instead of kicking back!
                Draw.z(Layer.turret);
                if (region.found()) {
                    Draw.rect(region, x, y,
                        region.width * region.scl() * shrinkScale,
                        region.height * region.scl() * shrinkScale,
                        rotation - 90f);
                }
                if (heatSprite.found() && heat > 0.01f) {
                    Draw.z(Layer.turret + 0.05f);
                    Draw.color(heatColor, heat);
                    Draw.rect(heatSprite, x, y,
                        heatSprite.width * heatSprite.scl() * shrinkScale,
                        heatSprite.height * heatSprite.scl() * shrinkScale,
                        rotation - 90f);
                }
                Draw.reset();
            }
        }
    }

    public static class ConflagrationTurret extends ItemTurret {
        public TextureRegion heatSprite;
        public TextureRegion baseRegion;

        public ConflagrationTurret(String name) {
            super(name);
            localizedName = "Conflagration";
            description = "Feeds on pressurized oil and raw combustibles to throw a massive, wall-piercing jet of fire at whatever enemy is farthest away.";
            requirements(Category.turret, with(
                Items.copper, 150,
                Items.lead, 120,
                Items.graphite, 75,
                Items.metaglass, 55,
                Items.silicon, 85
            ));

            size = 3;
            health = 2100;
            range = 24f * 8f; // 768 px = 24 tiles
            reload = 5.5f;
            inaccuracy = 6f;
            shootY = 6f;
            recoil = 1.4f;     // Steady push recoil like Scorch!
            recoilTime = 16f;
            rotateSpeed = 5.5f;
            shootCone = 35f;
            shootSound = Sounds.none;
            shoot = new ShootSpread(2, 4f);

            // Targets farthest enemy in range!
            unitSort = (u, x, y) -> -u.dst2(x, y);

            consumeLiquid(Liquids.oil, 18f / 60f);

            ammo(
                Items.coal, makeFlame(24f, 4, 1f, StatusEffects.burning),
                Items.sporePod, makeFlame(30f, 5, 1.1f, StatusEffects.burning),
                Items.pyratite, makeFlame(46f, 6, 1.25f, StatusEffects.melting)
            );
        }

        private BulletType makeFlame(float dmg, int mult, float reloadMult, StatusEffect st) {
            return new BulletType(5.8f, dmg) {{
                ammoMultiplier = mult;
                reloadMultiplier = reloadMult;
                lifetime = 35f;
                hitSize = 10f;
                pierce = true;
                pierceBuilding = true;
                pierceCap = -1; // Infinite pierce!
                status = st;
                statusDuration = 60f * 8f;
                makeFire = true;
                incendAmount = 2;
                incendChance = 0.7f;
                incendSpread = 6f;
                shootEffect = conflagFlameEffect;
                smokeEffect = Fx.none;
                hitEffect = Fx.fireHit;
                despawnEffect = Fx.none;
                hittable = false;
                reflectable = false;
                absorbable = false;
            }

                @Override
                public void draw(Bullet b) {
                    // Blue core at nozzle -> yellow/orange -> gray-black smoke at tip!
                    float t = b.fin();
                    Color col = Tmp.c1;
                    if (t < 0.16f) col.set(Color.valueOf("5cb3ff")).lerp(Color.valueOf("fff099"), t / 0.16f);
                    else if (t < 0.68f) col.set(Color.valueOf("ffd25a")).lerp(Color.valueOf("e34218"), (t - 0.16f) / 0.52f);
                    else col.set(Color.valueOf("66281c")).lerp(Color.valueOf("333336"), (t - 0.68f) / 0.32f);

                    Draw.z(Layer.bullet);
                    Draw.color(col, 0.85f * (1f - t * 0.45f));
                    Fill.circle(b.x, b.y, 2.8f + t * 5.5f);
                    Draw.reset();
                }
            };
        }

        @Override
        public void load() {
            super.load();
            TextureRegion body = findTex("conflagration");
            if (body.found()) {
                region = body;
                uiIcon = body;
                fullIcon = body;
            }
            baseRegion = Core.atlas.find(name + "-base");
            if (!baseRegion.found()) baseRegion = Core.atlas.find("block-" + size);
            heatSprite = findTex("conflagration-heat");
        }

        public class ConflagrationBuild extends ItemTurretBuild {
            private float flameWindup = 0f;
            private float idleReset = 0f;
            private boolean playedStart = false;

            @Override
            protected void updateShooting() {
                if (isShooting() && hasAmmo() && canConsume()) {
                    idleReset = 0f;
                    if (flameWindup < 0.2f) {
                        if (!playedStart) {
                            playedStart = true;
                            if (!Vars.headless && conflagStart != null) conflagStart.at(x, y);
                        }
                        flameWindup += delta() / 60f;
                        return; // Wait 0.2s flameStart before firing!
                    }
                    if (!Vars.headless && conflagLoop != null) {
                        Vars.control.sound.loop(conflagLoop, this, 0.8f);
                    }
                    super.updateShooting();
                } else {
                    idleReset += delta() / 60f;
                    if (idleReset >= 0.35f) {
                        flameWindup = 0f;
                        playedStart = false;
                    }
                }
            }

            @Override
            public void draw() {
                if (baseRegion.found()) {
                    Draw.z(Layer.turret - 0.05f);
                    Draw.rect(baseRegion, x, y);
                }

                float rx = x - Angles.trnsx(rotation, curRecoil);
                float ry = y - Angles.trnsy(rotation, curRecoil);
                Draw.z(Layer.turret);
                if (region.found()) {
                    Draw.rect(region, rx, ry, rotation - 90f);
                }
                if (heatSprite.found() && heat > 0.01f) {
                    Draw.z(Layer.turret + 0.05f);
                    Draw.color(heatColor, heat);
                    Draw.rect(heatSprite, rx, ry, rotation - 90f);
                }
                Draw.reset();
            }
        }
    }
}
