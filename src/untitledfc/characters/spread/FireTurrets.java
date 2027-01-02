package untitledfc.characters.spread;

import arc.Core;
import arc.Events;
import arc.audio.Sound;
import arc.graphics.Blending;
import arc.graphics.Color;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Fill;
import arc.graphics.g2d.Lines;
import arc.graphics.g2d.TextureRegion;
import arc.math.Angles;
import arc.math.Mathf;
import arc.struct.Seq;
import arc.util.Log;
import arc.util.Time;
import arc.util.Tmp;
import mindustry.Vars;
import mindustry.content.Fx;
import mindustry.content.Items;
import mindustry.content.Liquids;
import mindustry.content.StatusEffects;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.entities.bullet.BulletType;
import mindustry.entities.pattern.ShootSpread;
import mindustry.game.EventType.ResetEvent;
import mindustry.game.EventType.Trigger;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Bullet;
import mindustry.gen.Sounds;
import mindustry.gen.Unit;
import mindustry.graphics.Layer;
import mindustry.graphics.Pal;
import mindustry.type.Category;
import mindustry.type.Liquid;
import mindustry.ui.Bar;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.defense.turrets.Turret;
import mindustry.world.draw.DrawTurret;
import mindustry.world.meta.Stat;
import mindustry.world.meta.StatValues;

import static mindustry.type.ItemStack.with;

public class FireTurrets {
    public static Block morningStar, conflagration;

    private static TextureRegion fireExplosionRegion, fireBombRegion, morningHeatRegion;
    private static Sound bombSound = Sounds.explosion;
    private static Sound bombFallingSound = Sounds.none;

    private static final Seq<ScorchedZone> scorchedZones = new Seq<>();
    private static boolean eventsRegistered = false;

    public static void load() {
        registerZoneEvents();
        morningStar = new MorningStarTurret();
        conflagration = new ConflagrationTurret();
    }

    private static void registerZoneEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;

        Events.on(ResetEvent.class, e -> scorchedZones.clear());

        Events.run(Trigger.update, () -> {
            if (!Vars.state.isGame() || Vars.state.isPaused() || scorchedZones.isEmpty()) return;
            for (int i = scorchedZones.size - 1; i >= 0; i--) {
                ScorchedZone z = scorchedZones.get(i);
                z.life -= Time.delta;
                if (z.life <= 0f) {
                    scorchedZones.remove(i);
                    continue;
                }
                if (!Vars.net.client()) {
                    float dmg = (z.dps / 60f) * Time.delta;
                    Units.nearbyEnemies(z.team, z.x, z.y, z.radius, u -> {
                        if (u.isGrounded() && u.within(z.x, z.y, z.radius)) {
                            u.damage(dmg);
                            u.apply(StatusEffects.burning, 60f * 4f);
                        }
                    });
                }
            }
        });

        Events.run(Trigger.draw, () -> {
            if (Vars.headless || !Vars.state.isGame() || scorchedZones.isEmpty()) return;
            Draw.z(Layer.floor + 0.8f);
            for (int i = 0; i < scorchedZones.size; i++) {
                ScorchedZone z = scorchedZones.get(i);
                float fout = Mathf.clamp(z.life / Math.min(90f, z.maxLife), 0f, 1f);
                Draw.color(0.08f, 0.04f, 0.03f, 0.45f * fout);
                Fill.circle(z.x, z.y, z.radius);

                Draw.color(z.color, 0.34f * fout);
                Fill.circle(z.x, z.y, z.radius * (0.65f + Mathf.absin(Time.time + i * 7f, 6f, 0.12f)));

                Draw.color(z.color, Color.white, 0.3f);
                Draw.alpha(0.65f * fout);
                for (int p = 0; p < 5; p++) {
                    float ang = p * 72f + Time.time * 0.8f + i * 29f;
                    float dist = z.radius * Mathf.randomSeed(z.seed + p, 0.25f, 0.82f);
                    Fill.circle(
                        z.x + Angles.trnsx(ang, dist),
                        z.y + Angles.trnsy(ang, dist),
                        (1.4f + Mathf.absin(Time.time + p * 5f, 4f, 1.0f)) * fout
                    );
                }
            }
            Draw.reset();
        });
    }

    private static class ScorchedZone {
        float x, y, radius, dps, life, maxLife;
        long seed;
        Team team;
        Color color;
    }

    private static TextureRegion findTex(String name) {
        TextureRegion r = Core.atlas.find("untitled-fictional-characters-" + name);
        return r.found() ? r : Core.atlas.find(name);
    }

    private static Sound loadSoundSafe(String name, Sound fallback) {
        if (Vars.headless) return fallback;
        try {
            Sound existing = Core.assets.getOrNull("sounds/" + name + ".ogg", Sound.class);
            if (existing != null) return existing;
            if (Vars.tree != null && Vars.tree.resolve("sounds/" + name + ".ogg").exists()) {
                Sound s = Vars.tree.loadSound(name);
                if (s != null) return s;
            }
        } catch (Throwable err) {
            Log.err("Failed to load sound: " + name, err);
        }
        return fallback;
    }

    // Custom vertical mortar launch straight up out of Morning Star's center pit
    public static final Effect morningStarLaunch = new Effect(30f, 80f, e -> {
        float t = e.fin();
        Draw.z(Layer.effect);
        Lines.stroke(1.8f * e.fout());
        Draw.color(e.color, Color.white, 0.4f * (1f - t));
        Draw.alpha(0.75f * e.fout());
        Lines.circle(e.x, e.y, 4f + e.finpow() * 14f);

        for (int i = 0; i < 6; i++) {
            float sx = e.x + Mathf.randomSeed(e.id + i * 7L, -5f, 5f);
            float rise = e.finpow() * Mathf.randomSeed(e.id + i * 13L, 18f, 34f);
            Draw.color(Color.valueOf("36302e"), 0.55f * e.fout());
            Fill.circle(sx, e.y + rise, 1.5f + e.fout() * 3.4f);
        }

        for (int i = 0; i < 5; i++) {
            float sx = e.x + Mathf.randomSeed(e.id + i * 19L, -3.5f, 3.5f);
            float rise = e.finpow() * Mathf.randomSeed(e.id + i * 23L, 22f, 40f);
            Draw.color(Color.white, e.color, t);
            Fill.circle(sx, e.y + rise, 0.7f + e.fout() * 1.8f);
        }
        Draw.reset();
    });

    public static final Effect realisticFireExplosion = new Effect(48f, 140f, e -> {
        float t = e.fin();
        float lifeScale = t < 0.25f ? (t / 0.25f) : Mathf.clamp(1f - (t - 0.25f) / 0.75f, 0f, 1f);
        float sizeVar = Mathf.randomSeed(e.id + 3L, 0.75f, 1.35f);
        float dir8 = Mathf.randomSeed(e.id + 7L, 0, 7) * 45f;

        if (fireExplosionRegion != null && fireExplosionRegion.found()) {
            Draw.z(Layer.effect + 0.01f);
            Tmp.c1.set(e.color).lerp(Color.white, 0.25f * (1f - t)).a(lifeScale);
            Draw.color(Tmp.c1);
            float sz = (24f + 46f * (t < 0.3f ? t / 0.3f : 1f)) * sizeVar * lifeScale;
            Draw.rect(fireExplosionRegion, e.x, e.y, sz, sz, dir8);
        }

        Draw.z(Layer.effect);
        Draw.color(Color.valueOf("2b2726"), lifeScale * 0.75f);
        Angles.randLenVectors(e.id + 11L, 8, 4f + e.finpow() * 28f * sizeVar, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 6.5f * sizeVar);
        });

        Draw.z(Layer.effect + 0.02f);
        Tmp.c1.set(e.color).lerp(Color.white, 0.55f);
        Tmp.c2.set(e.color).mul(0.55f);
        Draw.color(Tmp.c1, Tmp.c2, t);
        Angles.randLenVectors(e.id + 19L, 10, 4f + e.finpow() * 34f * sizeVar, (vx, vy) -> {
            Fill.circle(e.x + vx, e.y + vy, e.fout() * 3.0f * sizeVar);
        });
        Draw.reset();
    });

    public static final Effect orbitalSmokeTrail = new Effect(24f, 60f, e -> {
        Draw.z(Layer.effect - 0.05f);
        Draw.color(Color.valueOf("3b3432"), e.color, 0.25f * e.fout());
        Draw.alpha(0.45f * e.fout());
        Fill.circle(e.x, e.y, 1.5f + e.fin() * 4.2f);
        Draw.reset();
    });

    private static Effect makeTripleScorchEffect(Color coreColor, Color midColor, Color darkColor) {
        return new Effect(36f, 235f, e -> {
            Draw.color(coreColor, midColor, darkColor, e.fin());
            Angles.randLenVectors(e.id, 10, e.finpow() * 228f, e.rotation, 12f, (x, y) -> {
                Fill.circle(e.x + x, e.y + y, 0.8f + e.fout() * 2.4f);
            });
            Angles.randLenVectors(e.id + 31L, 9, e.finpow() * 215f, e.rotation, 16f, (x, y) -> {
                Fill.circle(e.x + x, e.y + y, 0.65f + e.fout() * 2.1f);
            });
            Angles.randLenVectors(e.id + 67L, 8, e.finpow() * 235f, e.rotation, 8f, (x, y) -> {
                Fill.circle(e.x + x, e.y + y, 0.9f + e.fout() * 2.6f);
            });
            Draw.reset();
        });
    }

    public static final Effect conflagFlameCoal = makeTripleScorchEffect(
        Pal.lightFlame, Pal.darkFlame, Color.gray
    );
    public static final Effect conflagFlamePyra = makeTripleScorchEffect(
        Pal.lightPyraFlame, Pal.darkPyraFlame, Color.gray
    );

    public static class OrbitalData {
        public float startX, startY, tx, ty, offX, offY;
        public Unit target;
        public boolean locked, playedFall;
    }

    public static class OrbitalBulletType extends BulletType {
        public float fallSoundDurationTicks = 2.7f * 60f;
        public float minFlightTicks = 190f;
        public float lockBeforeImpactTicks = 30f;
        public float puddleLingerTicks = 7.5f * 60f;
        public float puddleRadius = 24f;
        public float puddleDps = 5f;
        public static final float ARC_HEIGHT = 80f;

        public OrbitalBulletType(float speed, float splashDmg, Color clr) {
            super(speed, 0f);
            splashDamage = splashDmg;
            splashDamageRadius = 28f;
            scaledSplashDamage = true;

            collides = false;
            collidesTiles = false;
            collidesAir = false;
            collidesGround = false;
            despawnHit = true;
            hittable = false;
            absorbable = false;
            reflectable = false;
            scaleLife = true;

            hitColor = clr;
            hitSound = Sounds.none;
            hitSoundVolume = 1.0f;
            hitEffect = realisticFireExplosion;
            despawnEffect = Fx.none;
            trailEffect = Fx.none;
            smokeEffect = Fx.none;
            shootEffect = morningStarLaunch;

            status = StatusEffects.burning;
            statusDuration = 60f * 10f;
            makeFire = true;
            incendAmount = 5;
            incendChance = 1.0f;
            incendSpread = 16f;
        }

        @Override
        public void init(Bullet b) {
            super.init(b);
            float tx = b.x + b.vel.x * b.lifetime;
            float ty = b.y + b.vel.y * b.lifetime;

            if (b.lifetime < minFlightTicks) {
                b.lifetime = minFlightTicks;
            }
            b.vel.setZero();

            OrbitalData data = new OrbitalData();
            data.startX = b.x;
            data.startY = b.y;
            data.tx = tx;
            data.ty = ty;

            Unit nearest = Units.closestEnemy(b.team, tx, ty, 110f, Unit::isGrounded);
            if (nearest != null) {
                data.target = nearest;
                float ang = Mathf.randomSeed(b.id + 5L, 360f);
                float err = Mathf.randomSeed(b.id + 13L, 8f, 20f);
                data.offX = Angles.trnsx(ang, err);
                data.offY = Angles.trnsy(ang, err);
            }
            b.data = data;
        }

        @Override
        public void update(Bullet b) {
            super.update(b);
            if (!(b.data instanceof OrbitalData data)) return;

            float remaining = b.lifetime - b.time;
            if (remaining <= lockBeforeImpactTicks) {
                data.locked = true;
            } else if (data.target != null && data.target.isAdded() && !data.target.dead) {
                float goalX = data.target.x + data.offX;
                float goalY = data.target.y + data.offY;
                data.tx = Mathf.lerpDelta(data.tx, goalX, 0.055f);
                data.ty = Mathf.lerpDelta(data.ty, goalY, 0.055f);

                float dst = Mathf.dst(data.startX, data.startY, data.tx, data.ty);
                if (dst > 460f) {
                    float a = Angles.angle(data.startX, data.startY, data.tx, data.ty);
                    data.tx = data.startX + Angles.trnsx(a, 460f);
                    data.ty = data.startY + Angles.trnsy(a, 460f);
                }
            }

            b.set(
                Mathf.lerp(data.startX, data.tx, b.fin()),
                Mathf.lerp(data.startY, data.ty, b.fin())
            );

            if (!Vars.headless) {
                float arcSin = Mathf.sin(b.fin() * Mathf.PI);
                if (b.timer(3, 3f)) {
                    float arcY = arcSin * ARC_HEIGHT;
                    orbitalSmokeTrail.at(b.x + Mathf.range(2f), b.y + arcY + Mathf.range(2f), 0f, hitColor);
                }

                if (!data.playedFall && remaining <= fallSoundDurationTicks) {
                    data.playedFall = true;
                    if (bombFallingSound != null && bombFallingSound != Sounds.none) {
                        bombFallingSound.at(data.tx, data.ty, 1f, 0.85f);
                    }
                }
            }
        }

        @Override
        public void hit(Bullet b, float x, float y) {
            super.hit(b, x, y);
            if (!Vars.headless && bombSound != null && bombSound != Sounds.none) {
                bombSound.at(x, y, 1f, hitSoundVolume);
            }
            if (scorchedZones.size < 40) {
                ScorchedZone z = new ScorchedZone();
                z.x = x;
                z.y = y;
                z.radius = puddleRadius;
                z.dps = puddleDps;
                z.life = puddleLingerTicks;
                z.maxLife = puddleLingerTicks;
                z.seed = b.id;
                z.team = b.team;
                z.color = hitColor;
                scorchedZones.add(z);
            }
        }

        @Override
        public void draw(Bullet b) {
            if (!(b.data instanceof OrbitalData data)) return;

            Draw.z(Layer.groundUnit - 0.5f);
            float lockAlpha = data.locked ? 0.92f : 0.62f;
            float outerRad = (8f + 12f * b.fout()) * (data.locked ? 0.9f : 1f);
            float innerRad = outerRad * 0.58f;

            Lines.stroke(data.locked ? 1.8f : 1.3f);
            Draw.color(hitColor, lockAlpha);
            Lines.square(data.tx, data.ty, outerRad, Time.time * 2.2f);
            Draw.color(hitColor, Color.white, 0.45f);
            Draw.alpha(lockAlpha);
            Lines.square(data.tx, data.ty, innerRad, -Time.time * 3.1f + 45f);

            float arcSin = Mathf.sin(b.fin() * Mathf.PI);
            float vis = Mathf.clamp(b.fin() * 12f, 0f, 1f);
            if (vis > 0.02f && fireBombRegion != null && fireBombRegion.found()) {
                Draw.z(Layer.groundUnit - 0.4f);
                Draw.color(0f, 0f, 0f, 0.3f * vis);
                Fill.circle(b.x, b.y, 5f * (1f - arcSin * 0.4f));
                float bx = b.x;
                float by = b.y + arcSin * ARC_HEIGHT;
                float scale = 1f + arcSin * 0.35f;
                float baseSz = 14f * scale;
                float spin = b.fin() * 360f + (b.id % 4) * 90f;

                Draw.z(Layer.flyingUnit + 1f);
                Draw.color(hitColor, 0.25f * vis);
                Draw.rect(fireBombRegion, bx, by, baseSz * 1.55f, baseSz * 1.55f, spin);

                Draw.color(hitColor, Color.white, 0.35f);
                Draw.alpha(0.42f * vis);
                Draw.rect(fireBombRegion, bx + Mathf.range(1.4f), by + Mathf.range(1.4f), baseSz * 1.25f, baseSz * 1.25f, spin + 18f);

                Draw.color(1f, 1f, 1f, 0.58f * vis);
                Draw.rect(fireBombRegion, bx, by, baseSz, baseSz, spin);
            }
            Draw.reset();
        }
    }

    public static class MorningStarTurret extends ItemTurret {
        public MorningStarTurret() {
            super("morningStar");
            localizedName = "Morning Star";
            category = Category.turret;
            size = 2;
            health = 960;
            range = 440f;
            minRange = 64f;
            reload = 220f;
            recoil = 2.4f;
            rotateSpeed = 4.2f;
            shootY = 0f;
            targetAir = false;
            targetGround = true;
            ammoPerShot = 2;
            maxAmmo = 30;
            inaccuracy = 7f;
            shootCone = 25f;
            shootSound = Sounds.shootArtillery;
            heatColor = Color.valueOf("ff6b1a");
            consumePower(8f);
            coolant = consumeCoolant(0.2f);
            requirements(Category.turret, with(Items.copper, 45, Items.lead, 35, Items.graphite, 30, Items.metaglass, 80));

            drawer = new DrawTurret() {
                @Override
                public void drawTurret(Turret block, TurretBuild build) {
                    float w = block.region.width * block.region.scl();
                    float h = block.region.height * block.region.scl();
                    float shrink = 1f - build.curRecoil * 0.16f;
                    Draw.rect(block.region, build.x, build.y, w * shrink, h * shrink, build.drawrot());
                    if (morningHeatRegion != null && morningHeatRegion.found() && build.heat > 0.001f) {
                        Draw.z(Layer.turretHeat);
                        Draw.color(block.heatColor, build.heat);
                        Draw.blend(Blending.additive);
                        Draw.rect(morningHeatRegion, build.x, build.y, w * shrink, h * shrink, build.drawrot());
                        Draw.blend();
                        Draw.color();
                    }
                }
            };

            shoot = new ShootSpread(3, 0f) {{
                shotDelay = 14f;
            }};

            ammo(
                Items.pyratite, makeBomb(55f, 28f, 6, 1.0f, 1.5f, 24f, Pal.lightPyraFlame),
                Items.blastCompound, makeBomb(80f, 28f * 1.2f, 6, 0.9f, 0.8f, 24f * 1.2f, Color.valueOf("ff5a36"))
            );
        }

        private BulletType makeBomb(float splashDmg, float radius, int mult, float reloadMult, float lingerMult, float zoneRad, Color clr) {
            return new OrbitalBulletType(4.2f, splashDmg, clr) {{
                splashDamageRadius = radius;
                ammoMultiplier = mult;
                reloadMultiplier = reloadMult;
                puddleLingerTicks = 7.5f * 60f * lingerMult;
                puddleRadius = zoneRad;
                puddleDps = 5f;
                lifetime = 220f;
                knockback = 1.2f;
            }};
        }

        @Override
        public void load() {
            super.load();
            fireExplosionRegion = findTex("fire-explode");
            fireBombRegion = findTex("fire-bomb");
            morningHeatRegion = findTex("morningStar-heat");
            bombSound = loadSoundSafe("bomb", Sounds.explosion);
            bombFallingSound = loadSoundSafe("bomb-falling", Sounds.none);
        }
    }

    public static class ConflagrationTurret extends ItemTurret {
        public final Liquid fuelLiquid = Liquids.oil;
        public final float fuelPerSecond = 8f;

        public ConflagrationTurret() {
            super("conflagration");
            localizedName = "Conflagration";
            category = Category.turret;
            size = 3;
            health = 2100;
            range = 220f;
            reload = 4f;
            recoil = 1.8f;
            rotateSpeed = 4.8f;
            shootY = 12f;
            shootCone = 28f;
            inaccuracy = 4f;
            targetAir = true;
            targetGround = true;
            maxAmmo = 45;
            hasLiquids = true;
            liquidCapacity = 60f;
            shootSound = Sounds.shootFlame;
            heatColor = Color.valueOf("ff6b1a");
            drawer = new DrawTurret();
            requirements(Category.turret, with(Items.copper, 110, Items.lead, 75, Items.graphite, 75, Items.metaglass, 50, Items.silicon, 90));

            ammo(
                Items.coal, makeFlame(16f, 4, 1.0f, conflagFlameCoal, Pal.lightFlame),
                Items.sporePod, makeFlame(20f, 5, 1.05f, conflagFlameCoal, Pal.lightFlame),
                Items.pyratite, makeFlame(27f, 6, 1.15f, conflagFlamePyra, Pal.lightPyraFlame)
            );
        }

        @Override
        public void init() {
            super.init();
            liquidFilter[fuelLiquid.id] = true;
        }

        @Override
        public void setStats() {
            super.setStats();
            stats.remove(Stat.ammo);
            stats.add(Stat.ammo, StatValues.ammo(ammoTypes));
        }

        @Override
        public void setBars() {
            super.setBars();
        }

        private BulletType makeFlame(float dmg, int mult, float reloadMult, Effect flameShootEffect, Color hitClr) {
            return new BulletType(6.4f, dmg) {{
                ammoMultiplier = mult;
                reloadMultiplier = reloadMult;
                lifetime = 36f;
                hitSize = 9f;
                pierce = true;
                pierceBuilding = true;
                pierceCap = -1;
                status = StatusEffects.burning;
                statusDuration = 60f * 8f;
                makeFire = true;
                incendAmount = 2;
                incendChance = 0.7f;
                incendSpread = 6f;
                shootEffect = flameShootEffect;
                hitEffect = Fx.hitFlameSmall;
                hitColor = hitClr;
                smokeEffect = Fx.none;
                despawnEffect = Fx.none;
                hittable = false;
                reflectable = false;
                absorbable = false;
            }

                @Override
                public void draw(Bullet b) {
                }
            };
        }

        @Override
        public void load() {
            super.load();
            fireExplosionRegion = findTex("fire-explode");
        }

        public class ConflagrationBuild extends ItemTurretBuild {
            @Override
            public boolean acceptLiquid(Building source, Liquid liquid) {
                return liquid == fuelLiquid && liquids.get(fuelLiquid) < liquidCapacity;
            }

            @Override
            public boolean shouldTurn() {
                return super.shouldTurn() && liquids.get(fuelLiquid) >= 0.05f;
            }

            @Override
            public void updateTile() {
                boolean hadFuel = liquids.get(fuelLiquid) >= 0.1f;
                if (!hadFuel) {
                    reloadCounter = 0f;
                }
                super.updateTile();
                if (isShooting() && hasAmmo() && hadFuel) {
                    liquids.remove(fuelLiquid, (fuelPerSecond / 60f) * edelta());
                }
            }
        }
    }
}