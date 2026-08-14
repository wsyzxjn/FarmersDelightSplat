package io.ib67.fdsplat.tomato;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 与世界查询无关的污渍放置、折角裁剪和坐标变换。 */
final class TomatoSplatGeometry {
    static final double FACE_EPSILON = 1.0e-5;
    private static final float MIN_EDGE_SCALE = 0.25f;

    private TomatoSplatGeometry() {
    }

    static List<EdgeDistance> orderedSurfaceEdges(Vec3 hit, Direction face, AABB surface) {
        return surfaceEdges(hit, face, surface).stream()
                .sorted(Comparator.comparingDouble(EdgeDistance::distance))
                .toList();
    }

    /** 按命中点到棱线的距离,生成以 1/16 为裁剪档位的两面折叠方案。 */
    static FoldPlan foldPlan(Vec3 hit, Direction mainFace, Direction foldedFace,
                             AABB surface, float preferredScale) {
        if (mainFace.getAxis() == foldedFace.getAxis()) {
            throw new IllegalArgumentException("Folded face must be perpendicular to the hit face");
        }

        Direction.Axis normalAxis = mainFace.getAxis();
        Direction.Axis foldedAxis = foldedFace.getAxis();
        Direction.Axis tangentAxis = remainingAxis(normalAxis, foldedAxis);
        double tangentWidth = surface.max(tangentAxis) - surface.min(tangentAxis);
        double mainDepth = surface.max(foldedAxis) - surface.min(foldedAxis);
        double foldedDepth = surface.max(normalAxis) - surface.min(normalAxis);
        double distanceToEdge = distanceToEdge(hit, foldedFace, surface);
        float scale = (float) Math.max(0, Math.min(preferredScale, tangentWidth));
        int cut = 15;

        // 裁剪档位取决于 distance/scale,非完整碰撞形状又可能反过来限制 scale。
        for (int iteration = 0; iteration < 4 && scale > 0; iteration++) {
            if (distanceToEdge >= scale / 2 - FACE_EPSILON) {
                scale = 0;
                break;
            }
            cut = quantizedCut(distanceToEdge, scale);
            double mainFraction = cut / 16d;
            double foldedFraction = (16 - cut) / 16d;
            scale = (float) Math.min(scale,
                    Math.min(mainDepth / mainFraction, foldedDepth / foldedFraction));
        }

        if (scale <= 0 || distanceToEdge >= scale / 2 - FACE_EPSILON) {
            Vec3 empty = vector(normalAxis, faceCoordinate(surface, mainFace),
                    foldedAxis, faceCoordinate(surface, foldedFace), tangentAxis, hit.get(tangentAxis));
            return new FoldPlan(empty, empty, empty, mainFace, foldedFace,
                    0, 15, 0, 0, "low_15", "high_15");
        }
        cut = quantizedCut(distanceToEdge, scale);

        double half = scale / 2d;
        double tangent = clamp(hit.get(tangentAxis),
                surface.min(tangentAxis) + half, surface.max(tangentAxis) - half);
        Vec3 seam = vector(
                normalAxis, faceCoordinate(surface, mainFace),
                foldedAxis, faceCoordinate(surface, foldedFace),
                tangentAxis, tangent);
        double quantizedOffset = (cut - 8) / 16d * scale;
        Vec3 mainOrigin = seam.subtract(foldedFace.getUnitVec3().scale(quantizedOffset));
        Vec3 foldedOrigin = seam.add(mainFace.getUnitVec3().scale(quantizedOffset));

        FaceOrientation mainOrientation = orientationWithRight(mainFace, foldedFace);
        FaceOrientation foldedOrientation = orientationForBasis(
                foldedFace, mainFace.getOpposite(), mainOrientation.up());
        String cutSuffix = String.format("%02d", cut);
        return new FoldPlan(seam, mainOrigin, foldedOrigin, mainFace, foldedFace, scale, cut,
                mainOrientation.spinDegrees(), foldedOrientation.spinDegrees(),
                "low_" + cutSuffix, "high_" + cutSuffix);
    }

    private static int quantizedCut(double distanceToEdge, float scale) {
        int cut = Math.round(8 + (float) (distanceToEdge / scale * 16));
        return Math.max(8, Math.min(15, cut));
    }

    private static double distanceToEdge(Vec3 hit, Direction edge, AABB surface) {
        double plane = faceCoordinate(surface, edge);
        return Math.max(0, edge.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? plane - hit.get(edge.getAxis())
                : hit.get(edge.getAxis()) - plane);
    }

    static AABB withAxisBounds(AABB box, Direction.Axis axis, double min, double max) {
        return switch (axis) {
            case X -> new AABB(min, box.minY, box.minZ, max, box.maxY, box.maxZ);
            case Y -> new AABB(box.minX, min, box.minZ, box.maxX, max, box.maxZ);
            case Z -> new AABB(box.minX, box.minY, min, box.maxX, box.maxY, max);
        };
    }

    static boolean isFoldBlocked(List<AABB> blockers, FoldPlan plan) {
        double edgePlane = plan.seam().get(plan.foldedFace().getAxis());
        return blockers.stream().anyMatch(blocker ->
                extendsPastEdge(blocker, plan.foldedFace(), edgePlane)
                        && overlapsFoldedPart(blocker, plan));
    }

    private static boolean extendsPastEdge(AABB box, Direction edge, double plane) {
        Direction.Axis axis = edge.getAxis();
        if (edge.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            return box.min(axis) <= plane + FACE_EPSILON && box.max(axis) > plane + FACE_EPSILON;
        }
        return box.max(axis) >= plane - FACE_EPSILON && box.min(axis) < plane - FACE_EPSILON;
    }

    private static boolean overlapsFoldedPart(AABB box, FoldPlan plan) {
        Direction.Axis normalAxis = plan.mainFace().getAxis();
        Direction.Axis tangentAxis = remainingAxis(normalAxis, plan.foldedFace().getAxis());
        double half = plan.scale() / 2d;
        double tangentMin = plan.seam().get(tangentAxis) - half;
        double tangentMax = plan.seam().get(tangentAxis) + half;

        double seamNormal = plan.seam().get(normalAxis);
        double foldedLength = plan.scale() * (16 - plan.cut()) / 16d;
        double inwardNormal = seamNormal
                - plan.mainFace().getAxisDirection().getStep() * foldedLength;
        double normalMin = Math.min(seamNormal, inwardNormal);
        double normalMax = Math.max(seamNormal, inwardNormal);
        return overlaps(box.min(tangentAxis), box.max(tangentAxis), tangentMin, tangentMax)
                && overlaps(box.min(normalAxis), box.max(normalAxis), normalMin, normalMax);
    }

    private static boolean overlaps(double firstMin, double firstMax, double secondMin, double secondMax) {
        return Math.min(firstMax, secondMax) - Math.max(firstMin, secondMin) > FACE_EPSILON;
    }

    private static List<EdgeDistance> surfaceEdges(Vec3 hit, Direction face, AABB surface) {
        Direction.Axis first = firstSurfaceAxis(face.getAxis());
        Direction.Axis second = secondSurfaceAxis(face.getAxis());
        return List.of(
                new EdgeDistance(axisDirection(first, Direction.AxisDirection.NEGATIVE),
                        Math.max(0, hit.get(first) - surface.min(first))),
                new EdgeDistance(axisDirection(first, Direction.AxisDirection.POSITIVE),
                        Math.max(0, surface.max(first) - hit.get(first))),
                new EdgeDistance(axisDirection(second, Direction.AxisDirection.NEGATIVE),
                        Math.max(0, hit.get(second) - surface.min(second))),
                new EdgeDistance(axisDirection(second, Direction.AxisDirection.POSITIVE),
                        Math.max(0, surface.max(second) - hit.get(second))));
    }

    static FaceOrientation orientationWithRight(Direction face, Direction wantedRight) {
        for (FaceOrientation orientation : faceOrientations(face)) {
            if (orientation.right() == wantedRight) {
                return orientation;
            }
        }
        throw new IllegalArgumentException("Wanted right direction must lie on the face");
    }

    static FaceOrientation orientationForBasis(Direction face, Direction wantedRight, Direction wantedUp) {
        for (FaceOrientation orientation : faceOrientations(face)) {
            if (orientation.right() == wantedRight && orientation.up() == wantedUp) {
                return orientation;
            }
        }
        throw new IllegalArgumentException("Texture basis does not match the face");
    }

    private static List<FaceOrientation> faceOrientations(Direction face) {
        Direction baseRight = surfaceRight(face);
        Direction baseUp = surfaceUp(face);
        Direction[][] rotations = {
                {baseRight, baseUp},
                {baseUp, baseRight.getOpposite()},
                {baseRight.getOpposite(), baseUp.getOpposite()},
                {baseUp.getOpposite(), baseRight}
        };
        List<FaceOrientation> orientations = new ArrayList<>(4);
        for (int quarterTurns = 0; quarterTurns < rotations.length; quarterTurns++) {
            orientations.add(new FaceOrientation(
                    quarterTurns * 90f, rotations[quarterTurns][0], rotations[quarterTurns][1]));
        }
        return orientations;
    }

    static Direction surfaceUp(Direction face) {
        return switch (face) {
            case UP -> Direction.NORTH;
            case DOWN -> Direction.SOUTH;
            default -> Direction.UP;
        };
    }

    static Direction surfaceRight(Direction face) {
        return switch (face) {
            case EAST -> Direction.NORTH;
            case WEST -> Direction.SOUTH;
            case SOUTH, UP, DOWN -> Direction.EAST;
            case NORTH -> Direction.WEST;
        };
    }

    static Placement fitToSurface(Vec3 hit, Direction face, AABB surface,
                                  float preferredScale, float spinDegrees) {
        Direction.Axis normalAxis = face.getAxis();
        Direction.Axis uAxis = firstSurfaceAxis(normalAxis);
        Direction.Axis vAxis = secondSurfaceAxis(normalAxis);

        double radians = Math.toRadians(spinDegrees);
        double projectionFactor = Math.abs(Math.cos(radians)) + Math.abs(Math.sin(radians));
        double width = surface.max(uAxis) - surface.min(uAxis);
        double height = surface.max(vAxis) - surface.min(vAxis);
        double maxScale = Math.max(0, (Math.min(width, height) - FACE_EPSILON * 2) / projectionFactor);
        double centeredHalfRoom = Math.max(0, Math.min(
                Math.min(hit.get(uAxis) - surface.min(uAxis), surface.max(uAxis) - hit.get(uAxis)),
                Math.min(hit.get(vAxis) - surface.min(vAxis), surface.max(vAxis) - hit.get(vAxis))));
        double centeredScale = centeredHalfRoom * 2 / projectionFactor;
        double minimumScale = Math.min(MIN_EDGE_SCALE, maxScale);
        float fittedScale = (float) Math.min(preferredScale, Math.max(minimumScale, centeredScale));
        double halfExtent = fittedScale * projectionFactor / 2;

        double u = clamp(hit.get(uAxis), surface.min(uAxis) + halfExtent, surface.max(uAxis) - halfExtent);
        double v = clamp(hit.get(vAxis), surface.min(vAxis) + halfExtent, surface.max(vAxis) - halfExtent);
        double normal = faceCoordinate(surface, face);
        return new Placement(vector(normalAxis, normal, uAxis, u, vAxis, v), fittedScale);
    }

    static Placement bestPlacement(Vec3 hit, Direction face, List<AABB> surfaces,
                                   float preferredScale, float spinDegrees) {
        Placement best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (AABB surface : surfaces) {
            Placement candidate = fitToSurface(hit, face, surface, preferredScale, spinDegrees);
            double distance = candidate.center().distanceToSqr(hit);
            if (best == null
                    || candidate.scale() > best.scale() + FACE_EPSILON
                    || Math.abs(candidate.scale() - best.scale()) <= FACE_EPSILON && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        if (best == null) {
            throw new IllegalArgumentException("At least one surface is required");
        }
        return best;
    }

    static Direction.Axis firstSurfaceAxis(Direction.Axis normalAxis) {
        return normalAxis == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
    }

    static Direction.Axis secondSurfaceAxis(Direction.Axis normalAxis) {
        return normalAxis == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
    }

    static Direction.Axis remainingAxis(Direction.Axis first, Direction.Axis second) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            if (axis != first && axis != second) {
                return axis;
            }
        }
        throw new IllegalArgumentException("Axes must be different");
    }

    static Direction axisDirection(Direction.Axis axis, Direction.AxisDirection direction) {
        return switch (axis) {
            case X -> direction == Direction.AxisDirection.POSITIVE ? Direction.EAST : Direction.WEST;
            case Y -> direction == Direction.AxisDirection.POSITIVE ? Direction.UP : Direction.DOWN;
            case Z -> direction == Direction.AxisDirection.POSITIVE ? Direction.SOUTH : Direction.NORTH;
        };
    }

    static double faceCoordinate(AABB box, Direction face) {
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? box.max(face.getAxis())
                : box.min(face.getAxis());
    }

    static boolean contains(AABB box, Direction.Axis axis, double value) {
        return value >= box.min(axis) - FACE_EPSILON && value <= box.max(axis) + FACE_EPSILON;
    }

    static double surfaceArea(AABB box, Direction.Axis uAxis, Direction.Axis vAxis) {
        return (box.max(uAxis) - box.min(uAxis)) * (box.max(vAxis) - box.min(vAxis));
    }

    static BlockPos offset(BlockPos origin,
                           Direction.Axis firstAxis, int first,
                           Direction.Axis secondAxis, int second) {
        int x = axisOffset(Direction.Axis.X, firstAxis, first, secondAxis, second);
        int y = axisOffset(Direction.Axis.Y, firstAxis, first, secondAxis, second);
        int z = axisOffset(Direction.Axis.Z, firstAxis, first, secondAxis, second);
        return origin.offset(x, y, z);
    }

    private static int axisOffset(Direction.Axis target,
                                  Direction.Axis firstAxis, int first,
                                  Direction.Axis secondAxis, int second) {
        return target == firstAxis ? first : target == secondAxis ? second : 0;
    }

    static double blockCoordinate(BlockPos pos, Direction.Axis axis) {
        return switch (axis) {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
        };
    }

    static AABB surfaceBox(Direction.Axis normalAxis, double minNormal, double maxNormal,
                           Direction.Axis uAxis, double minU, double maxU,
                           Direction.Axis vAxis, double minV, double maxV) {
        return new AABB(
                component(Direction.Axis.X, normalAxis, minNormal, uAxis, minU, vAxis, minV),
                component(Direction.Axis.Y, normalAxis, minNormal, uAxis, minU, vAxis, minV),
                component(Direction.Axis.Z, normalAxis, minNormal, uAxis, minU, vAxis, minV),
                component(Direction.Axis.X, normalAxis, maxNormal, uAxis, maxU, vAxis, maxV),
                component(Direction.Axis.Y, normalAxis, maxNormal, uAxis, maxU, vAxis, maxV),
                component(Direction.Axis.Z, normalAxis, maxNormal, uAxis, maxU, vAxis, maxV));
    }

    private static double clamp(double value, double min, double max) {
        if (min > max) {
            return (min + max) / 2;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static Vec3 vector(Direction.Axis firstAxis, double first,
                               Direction.Axis secondAxis, double second,
                               Direction.Axis thirdAxis, double third) {
        return new Vec3(
                component(Direction.Axis.X, firstAxis, first, secondAxis, second, thirdAxis, third),
                component(Direction.Axis.Y, firstAxis, first, secondAxis, second, thirdAxis, third),
                component(Direction.Axis.Z, firstAxis, first, secondAxis, second, thirdAxis, third));
    }

    private static double component(Direction.Axis target,
                                    Direction.Axis firstAxis, double first,
                                    Direction.Axis secondAxis, double second,
                                    Direction.Axis thirdAxis, double third) {
        if (target == firstAxis) {
            return first;
        }
        if (target == secondAxis) {
            return second;
        }
        if (target == thirdAxis) {
            return third;
        }
        throw new IllegalArgumentException("Axes must be a permutation of X, Y and Z");
    }

    record Placement(Vec3 center, float scale) {
    }

    record FoldPlan(Vec3 seam, Vec3 mainOrigin, Vec3 foldedOrigin,
                    Direction mainFace, Direction foldedFace, float scale, int cut,
                    float mainSpinDegrees, float foldedSpinDegrees,
                    String mainVariant, String foldedVariant) {
    }

    record EdgeDistance(Direction direction, double distance) {
    }

    record FaceOrientation(float spinDegrees, Direction right, Direction up) {
    }
}
