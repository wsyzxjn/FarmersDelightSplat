package io.ib67.fdsplat.tomato;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static io.ib67.fdsplat.tomato.TomatoSplatGeometry.FACE_EPSILON;

/** 负责读取世界碰撞形状,解析命中表面、共面方块和暴露折角。 */
final class TomatoSplatSurfaceResolver {
    private static final float MIN_VISIBLE_SCALE = 1f / 32f;

    private TomatoSplatSurfaceResolver() {
    }

    static Optional<AABB> findHitSurface(ServerLevel level, BlockHitResult hit) {
        BlockPos blockPos = hit.getBlockPos();
        List<AABB> boxes = collisionBoxes(level, blockPos);
        Vec3 localHit = hit.getLocation().subtract(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        return selectSurfaceBox(boxes, localHit, hit.getDirection()).map(box -> box.move(blockPos));
    }

    static List<AABB> findHitSurfaces(ServerLevel level, BlockHitResult hit, AABB baseSurface) {
        BlockPos blockPos = hit.getBlockPos();
        List<AABB> surfaces = new ArrayList<>();
        surfaces.add(baseSurface);

        boolean[][] supported = fullFaceGrid(level, blockPos, hit.getDirection(), baseSurface);
        if (supported[1][1]) {
            surfaces.addAll(mergedSurfaceRectangles(supported, blockPos, hit.getDirection(), baseSurface));
        }
        return surfaces;
    }

    static Optional<TomatoSplatGeometry.FoldPlan> findFoldPlan(ServerLevel level, BlockHitResult hit,
                                                               AABB baseSurface, float preferredScale) {
        for (TomatoSplatGeometry.EdgeDistance edge : TomatoSplatGeometry.orderedSurfaceEdges(
                hit.getLocation(), hit.getDirection(), baseSurface)) {
            if (edge.distance() >= preferredScale / 2 - FACE_EPSILON) {
                break;
            }
            AABB foldSurface = expandFoldSurface(
                    level, hit.getBlockPos(), hit.getDirection(), edge.direction(), baseSurface);
            TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                    hit.getLocation(), hit.getDirection(), edge.direction(), foldSurface, preferredScale);
            if (plan.scale() >= MIN_VISIBLE_SCALE && isFoldSurfaceExposed(level, hit, plan)) {
                return Optional.of(plan);
            }
        }
        return Optional.empty();
    }

    /** 折角棱线方向相邻方块同时具备两个面时,允许贴花继续跨过接缝。 */
    private static AABB expandFoldSurface(ServerLevel level, BlockPos origin,
                                          Direction mainFace, Direction foldedFace, AABB baseSurface) {
        Direction.Axis tangentAxis = TomatoSplatGeometry.remainingAxis(
                mainFace.getAxis(), foldedFace.getAxis());
        double min = baseSurface.min(tangentAxis);
        double max = baseSurface.max(tangentAxis);
        double originTangent = TomatoSplatGeometry.blockCoordinate(origin, tangentAxis);
        double mainPlane = TomatoSplatGeometry.faceCoordinate(baseSurface, mainFace);
        double foldedPlane = TomatoSplatGeometry.faceCoordinate(baseSurface, foldedFace);

        if (Math.abs(min - originTangent) <= FACE_EPSILON) {
            BlockPos previous = TomatoSplatGeometry.offset(
                    origin, tangentAxis, -1, mainFace.getAxis(), 0);
            if (hasFoldContinuation(level, previous, mainFace, mainPlane, foldedFace, foldedPlane)) {
                min = originTangent - 1;
            }
        }
        if (Math.abs(max - (originTangent + 1)) <= FACE_EPSILON) {
            BlockPos next = TomatoSplatGeometry.offset(
                    origin, tangentAxis, 1, mainFace.getAxis(), 0);
            if (hasFoldContinuation(level, next, mainFace, mainPlane, foldedFace, foldedPlane)) {
                max = originTangent + 2;
            }
        }
        return TomatoSplatGeometry.withAxisBounds(baseSurface, tangentAxis, min, max);
    }

    private static boolean hasFoldContinuation(ServerLevel level, BlockPos pos,
                                               Direction mainFace, double mainPlane,
                                               Direction foldedFace, double foldedPlane) {
        List<AABB> boxes = collisionBoxes(level, pos);
        return hasFullCoplanarFace(boxes, pos, mainFace, mainPlane)
                && hasFullCoplanarFace(boxes, pos, foldedFace, foldedPlane);
    }

    private static boolean isFoldSurfaceExposed(ServerLevel level, BlockHitResult hit,
                                                TomatoSplatGeometry.FoldPlan plan) {
        BlockPos origin = hit.getBlockPos();
        List<AABB> possibleBlockers = new ArrayList<>();
        Direction.Axis tangentAxis = TomatoSplatGeometry.remainingAxis(
                plan.mainFace().getAxis(), plan.foldedFace().getAxis());
        double edgePlane = plan.seam().get(plan.foldedFace().getAxis());

        for (int tangentOffset = -1; tangentOffset <= 1; tangentOffset++) {
            BlockPos alongEdge = TomatoSplatGeometry.offset(
                    origin, tangentAxis, tangentOffset, plan.mainFace().getAxis(), 0);
            possibleBlockers.addAll(worldCollisionBoxes(level, alongEdge));

            double blockEdge = TomatoSplatGeometry.blockCoordinate(
                    alongEdge, plan.foldedFace().getAxis());
            double neighborPlane = plan.foldedFace().getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? blockEdge + 1 : blockEdge;
            if (Math.abs(edgePlane - neighborPlane) <= FACE_EPSILON) {
                possibleBlockers.addAll(worldCollisionBoxes(level, alongEdge.relative(plan.foldedFace())));
            }
        }
        return !TomatoSplatGeometry.isFoldBlocked(possibleBlockers, plan);
    }

    private static boolean[][] fullFaceGrid(ServerLevel level, BlockPos origin,
                                            Direction face, AABB baseSurface) {
        Direction.Axis normalAxis = face.getAxis();
        Direction.Axis uAxis = TomatoSplatGeometry.firstSurfaceAxis(normalAxis);
        Direction.Axis vAxis = TomatoSplatGeometry.secondSurfaceAxis(normalAxis);
        double plane = TomatoSplatGeometry.faceCoordinate(baseSurface, face);
        boolean[][] supported = new boolean[3][3];

        for (int u = -1; u <= 1; u++) {
            for (int v = -1; v <= 1; v++) {
                BlockPos pos = TomatoSplatGeometry.offset(origin, uAxis, u, vAxis, v);
                supported[u + 1][v + 1] = hasFullCoplanarFace(
                        collisionBoxes(level, pos), pos, face, plane);
            }
        }
        return supported;
    }

    private static boolean hasFullCoplanarFace(List<AABB> boxes, BlockPos pos,
                                               Direction face, double worldPlane) {
        Direction.Axis normalAxis = face.getAxis();
        Direction.Axis uAxis = TomatoSplatGeometry.firstSurfaceAxis(normalAxis);
        Direction.Axis vAxis = TomatoSplatGeometry.secondSurfaceAxis(normalAxis);
        double normalOffset = TomatoSplatGeometry.blockCoordinate(pos, normalAxis);
        return boxes.stream().anyMatch(box ->
                Math.abs(TomatoSplatGeometry.faceCoordinate(box, face) + normalOffset - worldPlane)
                        <= FACE_EPSILON
                        && box.min(uAxis) <= FACE_EPSILON
                        && box.max(uAxis) >= 1 - FACE_EPSILON
                        && box.min(vAxis) <= FACE_EPSILON
                        && box.max(vAxis) >= 1 - FACE_EPSILON);
    }

    static List<AABB> mergedSurfaceRectangles(boolean[][] supported, BlockPos origin,
                                              Direction face, AABB baseSurface) {
        if (supported.length != 3 || supported[0].length != 3
                || supported[1].length != 3 || supported[2].length != 3) {
            throw new IllegalArgumentException("Surface grid must be 3x3");
        }

        Direction.Axis normalAxis = face.getAxis();
        Direction.Axis uAxis = TomatoSplatGeometry.firstSurfaceAxis(normalAxis);
        Direction.Axis vAxis = TomatoSplatGeometry.secondSurfaceAxis(normalAxis);
        double originU = TomatoSplatGeometry.blockCoordinate(origin, uAxis);
        double originV = TomatoSplatGeometry.blockCoordinate(origin, vAxis);
        List<AABB> rectangles = new ArrayList<>();

        for (int minU = 0; minU <= 1; minU++) {
            for (int maxU = 1; maxU <= 2; maxU++) {
                for (int minV = 0; minV <= 1; minV++) {
                    for (int maxV = 1; maxV <= 2; maxV++) {
                        if (!allSupported(supported, minU, maxU, minV, maxV)) {
                            continue;
                        }
                        rectangles.add(TomatoSplatGeometry.surfaceBox(
                                normalAxis, baseSurface.min(normalAxis), baseSurface.max(normalAxis),
                                uAxis, originU + minU - 1, originU + maxU,
                                vAxis, originV + minV - 1, originV + maxV));
                    }
                }
            }
        }
        return rectangles;
    }

    private static boolean allSupported(boolean[][] supported,
                                        int minU, int maxU, int minV, int maxV) {
        for (int u = minU; u <= maxU; u++) {
            for (int v = minV; v <= maxV; v++) {
                if (!supported[u][v]) {
                    return false;
                }
            }
        }
        return true;
    }

    static Optional<AABB> selectSurfaceBox(List<AABB> boxes, Vec3 localHit, Direction face) {
        Direction.Axis normalAxis = face.getAxis();
        Direction.Axis uAxis = TomatoSplatGeometry.firstSurfaceAxis(normalAxis);
        Direction.Axis vAxis = TomatoSplatGeometry.secondSurfaceAxis(normalAxis);
        double hitNormal = localHit.get(normalAxis);

        return boxes.stream()
                .filter(box -> Math.abs(TomatoSplatGeometry.faceCoordinate(box, face) - hitNormal)
                        <= FACE_EPSILON)
                .filter(box -> TomatoSplatGeometry.contains(box, uAxis, localHit.get(uAxis)))
                .filter(box -> TomatoSplatGeometry.contains(box, vAxis, localHit.get(vAxis)))
                .max((left, right) -> Double.compare(
                        TomatoSplatGeometry.surfaceArea(left, uAxis, vAxis),
                        TomatoSplatGeometry.surfaceArea(right, uAxis, vAxis)));
    }

    private static List<AABB> collisionBoxes(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos)
                .getCollisionShape(level, pos, CollisionContext.empty())
                .toAabbs();
    }

    private static List<AABB> worldCollisionBoxes(ServerLevel level, BlockPos pos) {
        return collisionBoxes(level, pos).stream().map(box -> box.move(pos)).toList();
    }
}
