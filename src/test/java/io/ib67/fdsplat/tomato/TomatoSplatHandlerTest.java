package io.ib67.fdsplat.tomato;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TomatoSplatHandlerTest {

    private static final double EPS = 1e-4;
    private static final AABB UNIT_BLOCK = new AABB(0, 0, 0, 1, 1, 1);

    @Test
    void centeredSplatKeepsPreferredSize() {
        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.fitToSurface(
                new Vec3(1, 0.5, 0.5), Direction.EAST, UNIT_BLOCK, 0.6f, 0f);

        assertEquals(new Vec3(1, 0.5, 0.5), placement.center());
        assertEquals(0.6f, placement.scale(), EPS);
        assertFits(placement, Direction.EAST, UNIT_BLOCK, 0f);
    }

    @Test
    void rotatedSplatIsMovedInsideAtCorner() {
        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.fitToSurface(
                new Vec3(1, 0.97, 0.03), Direction.EAST, UNIT_BLOCK, 0.675f, 45f);

        assertTrue(placement.center().y < 0.97);
        assertTrue(placement.center().z > 0.03);
        assertEquals(0.25f, placement.scale(), EPS);
        assertFits(placement, Direction.EAST, UNIT_BLOCK, 45f);
    }

    @Test
    void nearEdgeShrinksBeforeMovingImpactCenter() {
        Vec3 hit = new Vec3(1, 0.2, 0.5);
        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.fitToSurface(
                hit, Direction.EAST, UNIT_BLOCK, 0.6f, 0f);

        assertEquals(hit.x, placement.center().x, EPS);
        assertEquals(hit.y, placement.center().y, EPS);
        assertEquals(hit.z, placement.center().z, EPS);
        assertEquals(0.4f, placement.scale(), EPS);
        assertFits(placement, Direction.EAST, UNIT_BLOCK, 0f);
    }

    @Test
    void narrowCollisionFaceShrinksSplat() {
        AABB slabSide = new AABB(0, 0, 0, 1, 0.5, 1);
        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.fitToSurface(
                new Vec3(1, 0.25, 0.5), Direction.EAST, slabSide, 0.675f, 45f);

        assertTrue(placement.scale() < 0.354f);
        assertTrue(placement.scale() > 0.353f);
        assertFits(placement, Direction.EAST, slabSide, 45f);
    }

    @Test
    void fitsAllSixFaceDirections() {
        for (Direction face : Direction.values()) {
            Vec3 hit = switch (face) {
                case EAST -> new Vec3(1, 0.94, 0.06);
                case WEST -> new Vec3(0, 0.94, 0.06);
                case UP -> new Vec3(0.94, 1, 0.06);
                case DOWN -> new Vec3(0.94, 0, 0.06);
                case SOUTH -> new Vec3(0.94, 0.06, 1);
                case NORTH -> new Vec3(0.94, 0.06, 0);
            };
            TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.fitToSurface(
                    hit, face, UNIT_BLOCK, 0.65f, 31f);
            assertFits(placement, face, UNIT_BLOCK, 31f);
        }
    }

    @Test
    void selectsActuallyHitBoxFromStairLikeShape() {
        AABB lowerStep = new AABB(0, 0, 0, 1, 0.5, 1);
        AABB upperStep = new AABB(0, 0.5, 0, 0.5, 1, 1);
        List<AABB> boxes = List.of(lowerStep, upperStep);

        AABB selectedUpper = TomatoSplatSurfaceResolver.selectSurfaceBox(
                boxes, new Vec3(0.25, 1, 0.5), Direction.UP).orElseThrow();
        AABB selectedLower = TomatoSplatSurfaceResolver.selectSurfaceBox(
                boxes, new Vec3(0.75, 0.5, 0.5), Direction.UP).orElseThrow();

        assertSame(upperStep, selectedUpper);
        assertSame(lowerStep, selectedLower);
    }

    @Test
    void ignoresAabbWhoseFaceWasNotHit() {
        AABB slab = new AABB(0, 0, 0, 1, 0.5, 1);
        assertTrue(TomatoSplatSurfaceResolver.selectSurfaceBox(
                List.of(slab), new Vec3(0.5, 1, 0.5), Direction.UP).isEmpty());
    }

    @Test
    void fullNeighborAllowsSplatToCrossSharedEdge() {
        boolean[][] supported = gridWith(1, 1, 1, 2);
        List<AABB> surfaces = new ArrayList<>();
        surfaces.add(UNIT_BLOCK);
        surfaces.addAll(TomatoSplatSurfaceResolver.mergedSurfaceRectangles(
                supported, BlockPos.ZERO, Direction.EAST, UNIT_BLOCK));
        Vec3 hit = new Vec3(1, 0.5, 0.95);

        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.bestPlacement(
                hit, Direction.EAST, surfaces, 0.6f, 0f);

        assertEquals(0.6f, placement.scale(), EPS);
        assertEquals(hit.x, placement.center().x, EPS);
        assertEquals(hit.y, placement.center().y, EPS);
        assertEquals(hit.z, placement.center().z, EPS);
    }

    @Test
    void fourCoplanarBlocksAllowSplatAcrossTheirCorner() {
        boolean[][] supported = gridWith(1, 1, 2, 1, 1, 2, 2, 2);
        List<AABB> surfaces = new ArrayList<>();
        surfaces.add(UNIT_BLOCK);
        surfaces.addAll(TomatoSplatSurfaceResolver.mergedSurfaceRectangles(
                supported, BlockPos.ZERO, Direction.EAST, UNIT_BLOCK));
        Vec3 hit = new Vec3(1, 1, 1);

        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.bestPlacement(
                hit, Direction.EAST, surfaces, 0.675f, 45f);

        assertEquals(0.675f, placement.scale(), EPS);
        assertEquals(hit.x, placement.center().x, EPS);
        assertEquals(hit.y, placement.center().y, EPS);
        assertEquals(hit.z, placement.center().z, EPS);
    }

    @Test
    void missingDiagonalDoesNotTreatLShapeAsSolidRectangle() {
        boolean[][] supported = gridWith(1, 1, 2, 1, 1, 2);
        List<AABB> surfaces = new ArrayList<>();
        surfaces.add(UNIT_BLOCK);
        surfaces.addAll(TomatoSplatSurfaceResolver.mergedSurfaceRectangles(
                supported, BlockPos.ZERO, Direction.EAST, UNIT_BLOCK));

        TomatoSplatGeometry.Placement placement = TomatoSplatGeometry.bestPlacement(
                new Vec3(1, 1, 1), Direction.EAST, surfaces, 0.675f, 45f);

        assertEquals(0.25f, placement.scale(), EPS);
    }

    @Test
    void mergedNorthWallKeepsNormalPlane() {
        boolean[][] supported = gridWith(1, 1, 2, 1);
        AABB northFaceBlock = new AABB(10, 20, 30, 11, 21, 31);
        List<AABB> rectangles = TomatoSplatSurfaceResolver.mergedSurfaceRectangles(
                supported, new BlockPos(10, 20, 30), Direction.NORTH, northFaceBlock);

        AABB expanded = rectangles.stream()
                .filter(box -> box.getXsize() == 2 && box.getYsize() == 1)
                .findFirst()
                .orElseThrow();
        assertEquals(30, expanded.minZ, EPS);
        assertEquals(31, expanded.maxZ, EPS);
    }

    @Test
    void foldPlanSupportsEveryFaceAndEveryPerpendicularEdge() {
        for (Direction face : Direction.values()) {
            Direction up = TomatoSplatGeometry.surfaceUp(face);
            Direction right = TomatoSplatGeometry.surfaceRight(face);
            for (Direction edge : new Direction[]{up, up.getOpposite(), right, right.getOpposite()}) {
                Vec3 hit = nearEdgeHit(face, edge, 0.1);
                TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                        hit, face, edge, UNIT_BLOCK, 0.6f);

                assertEquals(face, plan.mainFace());
                assertEquals(edge, plan.foldedFace());
                assertEquals(0.6f, plan.scale(), EPS);
                assertEquals(11, plan.cut());
                assertEquals("low_11", plan.mainVariant());
                assertEquals("high_11", plan.foldedVariant());
                assertTrue(plan.mainOrigin().distanceTo(hit) <= plan.scale() / 32 + EPS,
                        "quantized origin remains near impact point");
                assertFoldFits(plan, UNIT_BLOCK);
            }
        }
    }

    @Test
    void foldRatioChangesWithDistanceFromEdge() {
        TomatoSplatGeometry.FoldPlan almostOnEdge = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.99, 0.5), Direction.EAST, Direction.UP, UNIT_BLOCK, 0.6f);
        TomatoSplatGeometry.FoldPlan fartherFromEdge = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.75, 0.5), Direction.EAST, Direction.UP, UNIT_BLOCK, 0.6f);

        assertEquals(8, almostOnEdge.cut(), "near edge should be close to 50:50");
        assertEquals(15, fartherFromEdge.cut(), "farther hit should leave only a small overflow");
        assertTrue(almostOnEdge.cut() < fartherFromEdge.cut());
    }

    @Test
    void thinCollisionShapeLimitsFoldedHalfToAvailableDepth() {
        AABB thinEastPanel = new AABB(0.9375, 0, 0, 1, 1, 1);
        TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.98, 0.5), Direction.EAST, Direction.UP, thinEastPanel, 0.6f);

        assertTrue(plan.scale() > 0);
        assertTrue(plan.scale() < 0.2f);
        assertFoldFits(plan, thinEastPanel);
    }

    @Test
    void foldNearThreeFaceVertexMovesAlongEdgeInsteadOfFloating() {
        TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.98, 0.98), Direction.EAST, Direction.UP, UNIT_BLOCK, 0.6f);

        assertEquals(0.7, plan.seam().z, EPS);
        assertFoldFits(plan, UNIT_BLOCK);
    }

    @Test
    void foldedSplatCanCrossTangentSeamAndCoverFourBlockFaces() {
        AABB twoBlocksAlongEdge = TomatoSplatGeometry.withAxisBounds(
                UNIT_BLOCK, Direction.Axis.Z, 0, 2);
        TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.9, 1), Direction.EAST, Direction.UP, twoBlocksAlongEdge, 0.6f);

        assertEquals(1, plan.seam().z, EPS);
        assertTrue(plan.seam().z - plan.scale() / 2 < 1);
        assertTrue(plan.seam().z + plan.scale() / 2 > 1);
        assertFoldFits(plan, twoBlocksAlongEdge);
    }

    @Test
    void occupiedOuterSideBlocksCornerFold() {
        TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.98, 0.5), Direction.EAST, Direction.UP, UNIT_BLOCK, 0.6f);
        AABB blockAbove = new AABB(0, 1, 0, 1, 2, 1);

        assertTrue(TomatoSplatGeometry.isFoldBlocked(List.of(blockAbove), plan));
    }

    @Test
    void collisionOutsideFoldedFootprintDoesNotBlockCorner() {
        TomatoSplatGeometry.FoldPlan plan = TomatoSplatGeometry.foldPlan(
                new Vec3(1, 0.98, 0.5), Direction.EAST, Direction.UP, UNIT_BLOCK, 0.6f);
        AABB distantPartAbove = new AABB(0, 1, 0.81, 1, 2, 1);

        assertFalse(TomatoSplatGeometry.isFoldBlocked(List.of(distantPartAbove), plan));
    }

    @Test
    void cornerCandidatesCanBeSortedWithoutMutatingImmutableSourceList() {
        List<Direction> ordered = TomatoSplatGeometry.orderedSurfaceEdges(
                        new Vec3(1, 0.05, 0.8), Direction.EAST, UNIT_BLOCK)
                .stream()
                .map(TomatoSplatGeometry.EdgeDistance::direction)
                .toList();

        assertIterableEquals(List.of(Direction.DOWN, Direction.SOUTH, Direction.NORTH, Direction.UP), ordered);
    }

    private static boolean[][] gridWith(int... coordinates) {
        boolean[][] grid = new boolean[3][3];
        for (int i = 0; i < coordinates.length; i += 2) {
            grid[coordinates[i]][coordinates[i + 1]] = true;
        }
        return grid;
    }

    private static void assertFits(TomatoSplatGeometry.Placement placement,
                                   Direction face, AABB surface, float spinDegrees) {
        Direction.Axis normal = face.getAxis();
        Direction.Axis u = normal == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        Direction.Axis v = normal == Direction.Axis.Z ? Direction.Axis.Y : Direction.Axis.Z;
        double radians = Math.toRadians(spinDegrees);
        double halfExtent = placement.scale()
                * (Math.abs(Math.cos(radians)) + Math.abs(Math.sin(radians))) / 2;

        assertTrue(placement.center().get(u) - halfExtent >= surface.min(u) - EPS, face + " min u");
        assertTrue(placement.center().get(u) + halfExtent <= surface.max(u) + EPS, face + " max u");
        assertTrue(placement.center().get(v) - halfExtent >= surface.min(v) - EPS, face + " min v");
        assertTrue(placement.center().get(v) + halfExtent <= surface.max(v) + EPS, face + " max v");
        double expectedNormal = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                ? surface.max(normal)
                : surface.min(normal);
        assertEquals(expectedNormal, placement.center().get(normal), EPS, face + " normal");
    }

    private static Vec3 faceCenter(Direction face) {
        return switch (face) {
            case EAST -> new Vec3(1, 0.5, 0.5);
            case WEST -> new Vec3(0, 0.5, 0.5);
            case UP -> new Vec3(0.5, 1, 0.5);
            case DOWN -> new Vec3(0.5, 0, 0.5);
            case SOUTH -> new Vec3(0.5, 0.5, 1);
            case NORTH -> new Vec3(0.5, 0.5, 0);
        };
    }

    private static Vec3 nearEdgeHit(Direction face, Direction edge, double distance) {
        Vec3 center = faceCenter(face);
        double boundary = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        return withCoordinate(center, edge.getAxis(), boundary - step(edge) * distance);
    }

    private static Vec3 withCoordinate(Vec3 vector, Direction.Axis axis, double value) {
        return switch (axis) {
            case X -> new Vec3(value, vector.y, vector.z);
            case Y -> new Vec3(vector.x, value, vector.z);
            case Z -> new Vec3(vector.x, vector.y, value);
        };
    }

    private static void assertFoldFits(TomatoSplatGeometry.FoldPlan plan, AABB surface) {
        Direction.Axis normal = plan.mainFace().getAxis();
        Direction.Axis folded = plan.foldedFace().getAxis();
        Direction.Axis tangent = Direction.Axis.values()[3 - normal.ordinal() - folded.ordinal()];
        double half = plan.scale() / 2d;

        assertTrue(plan.seam().get(tangent) - half >= surface.min(tangent) - EPS, "tangent min");
        assertTrue(plan.seam().get(tangent) + half <= surface.max(tangent) + EPS, "tangent max");

        double mainLength = plan.scale() * plan.cut() / 16d;
        double mainInward = plan.seam().get(folded) - step(plan.foldedFace()) * mainLength;
        assertTrue(mainInward >= surface.min(folded) - EPS && mainInward <= surface.max(folded) + EPS,
                "main half depth");
        double foldedLength = plan.scale() * (16 - plan.cut()) / 16d;
        double foldedInward = plan.seam().get(normal) - step(plan.mainFace()) * foldedLength;
        assertTrue(foldedInward >= surface.min(normal) - EPS && foldedInward <= surface.max(normal) + EPS,
                "folded half depth");

        double cutOffset = (plan.cut() - 8) / 16d * plan.scale();
        Vec3 mainSeam = plan.mainOrigin().add(plan.foldedFace().getUnitVec3().scale(cutOffset));
        Vec3 foldedSeam = plan.foldedOrigin().subtract(plan.mainFace().getUnitVec3().scale(cutOffset));
        assertEquals(plan.seam().x, mainSeam.x, EPS, "main seam x");
        assertEquals(plan.seam().y, mainSeam.y, EPS, "main seam y");
        assertEquals(plan.seam().z, mainSeam.z, EPS, "main seam z");
        assertEquals(plan.seam().x, foldedSeam.x, EPS, "folded seam x");
        assertEquals(plan.seam().y, foldedSeam.y, EPS, "folded seam y");
        assertEquals(plan.seam().z, foldedSeam.z, EPS, "folded seam z");
    }

    private static int step(Direction direction) {
        return direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : -1;
    }
}
