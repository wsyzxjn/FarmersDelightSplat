package io.ib67.fdsplat.tomato;

import eu.pb4.polymer.virtualentity.api.attachment.ChunkAttachment;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/** 腐烂番茄命中方块后创建临时污渍的编排入口。 */
public final class TomatoSplatHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(TomatoSplatHandler.class);
    private static final float MIN_VISIBLE_SCALE = 1f / 32f;

    private TomatoSplatHandler() {
    }

    public static void spawn(ServerLevel level, BlockHitResult hit) {
        Optional<AABB> hitSurface = TomatoSplatSurfaceResolver.findHitSurface(level, hit);
        if (hitSurface.isEmpty()) {
            LOGGER.debug("[FarmersDelightSplat] skipped splat without matching collision surface at {}", hit.getLocation());
            return;
        }

        List<AABB> surfaces = TomatoSplatSurfaceResolver.findHitSurfaces(level, hit, hitSurface.get());
        RandomSource random = level.getRandom();
        float preferredScale = TomatoSplatHolder.randomScale(random);
        float spinDegrees = random.nextFloat() * 360f;
        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.bestPlacement(
                hit.getLocation(), hit.getDirection(), surfaces, preferredScale, spinDegrees);

        if (placement.scale() < preferredScale - TomatoSplatGeometry.FACE_EPSILON) {
            Optional<TomatoSplatGeometry.FoldPlan> foldPlan = TomatoSplatSurfaceResolver.findFoldPlan(
                    level, hit, hitSurface.get(), preferredScale);
            if (foldPlan.isPresent()) {
                spawnFolded(level, foldPlan.get());
                return;
            }
        }

        if (placement.scale() >= MIN_VISIBLE_SCALE) {
            spawnFlat(level, hit, placement, spinDegrees);
        }
    }

    private static void spawnFlat(ServerLevel level, BlockHitResult hit,
                                  TomatoSplatGeometry.Placement placement, float spinDegrees) {
        Vec3 position = placement.center().add(
                hit.getDirection().getUnitVec3().scale(TomatoSplatHolder.SURFACE_OFFSET));
        TomatoSplatHolder holder = new TomatoSplatHolder(
                hit.getDirection(), placement.scale(), spinDegrees);
        ChunkAttachment.ofTicking(holder, level, position);
        LOGGER.debug("[FarmersDelightSplat] created splat at ({}, {}, {}) face={} scale={} spin={}",
                String.format("%.3f", position.x), String.format("%.3f", position.y),
                String.format("%.3f", position.z), hit.getDirection(),
                String.format("%.3f", placement.scale()), String.format("%.1f", spinDegrees));
    }

    private static void spawnFolded(ServerLevel level, TomatoSplatGeometry.FoldPlan plan) {
        Vec3 mainOffset = plan.mainOrigin().subtract(plan.seam()).add(
                plan.mainFace().getUnitVec3().scale(TomatoSplatHolder.SURFACE_OFFSET));
        Vec3 foldedOffset = plan.foldedOrigin().subtract(plan.seam()).add(
                plan.foldedFace().getUnitVec3().scale(TomatoSplatHolder.SURFACE_OFFSET));
        TomatoSplatHolder holder = new TomatoSplatHolder(List.of(
                new TomatoSplatHolder.Part(
                        plan.mainFace(), plan.scale(), plan.mainSpinDegrees(), plan.mainVariant(), mainOffset),
                new TomatoSplatHolder.Part(
                        plan.foldedFace(), plan.scale(), plan.foldedSpinDegrees(), plan.foldedVariant(), foldedOffset)
        ));
        ChunkAttachment.ofTicking(holder, level, plan.seam());

        LOGGER.debug("[FarmersDelightSplat] created folded splat at ({}, {}, {}) faces={}->{} ratio={}:{} scale={}",
                String.format("%.3f", plan.seam().x), String.format("%.3f", plan.seam().y),
                String.format("%.3f", plan.seam().z), plan.mainFace(), plan.foldedFace(),
                plan.cut(), 16 - plan.cut(), String.format("%.3f", plan.scale()));
    }
}
