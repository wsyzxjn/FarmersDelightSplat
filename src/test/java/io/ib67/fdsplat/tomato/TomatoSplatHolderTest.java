package io.ib67.fdsplat.tomato;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TomatoSplatHolderTest {

    private static final float EPS = 1e-3f;

    /** 把四元数应用到向量 */
    private static Vector3f apply(Quaternionf q, Vector3f v) {
        return q.transform(v);
    }

    @Test
    void faceRotationMapsModelFrontToEveryFaceNormal() {
        // 模型前脸是 +Z(参考面),旋转后必须指向碰撞面法线
        for (Direction dir : Direction.values()) {
            Quaternionf q = TomatoSplatHolder.faceRotation(dir, 0f);
            Vector3f front = apply(q, new Vector3f(0f, 0f, 1f));
            Vector3f normal = dir.step();
            assertEquals(normal.x(), front.x(), EPS, dir + " x");
            assertEquals(normal.y(), front.y(), EPS, dir + " y");
            assertEquals(normal.z(), front.z(), EPS, dir + " z");
        }
    }

    @Test
    void faceRotationKeepsTextureUpVerticalOnWalls() {
        // 墙面印记:贴图的"上"方向(模型 +Y)旋转后应仍朝世界 +Y
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Quaternionf q = TomatoSplatHolder.faceRotation(dir, 0f);
            Vector3f up = apply(q, new Vector3f(0f, 1f, 0f));
            assertEquals(1f, up.y(), EPS, dir + " up.y");
            assertEquals(0f, up.x(), EPS, dir + " up.x");
            assertEquals(0f, up.z(), EPS, dir + " up.z");
        }
    }

    @Test
    void faceRotationHandlesFloorAndCeiling() {
        Quaternionf up = TomatoSplatHolder.faceRotation(Direction.UP, 0f);
        Vector3f upFront = apply(up, new Vector3f(0f, 0f, 1f));
        assertEquals(0f, upFront.x(), EPS);
        assertEquals(1f, upFront.y(), EPS);
        assertEquals(0f, upFront.z(), EPS);

        Quaternionf down = TomatoSplatHolder.faceRotation(Direction.DOWN, 0f);
        Vector3f downFront = apply(down, new Vector3f(0f, 0f, 1f));
        assertEquals(0f, downFront.x(), EPS);
        assertEquals(-1f, downFront.y(), EPS);
        assertEquals(0f, downFront.z(), EPS);
    }

    @Test
    void faceRotationSpinOnlyRotatesInPlane() {
        // 随机自旋不能改变前脸方向,只能绕法线转
        Quaternionf q = TomatoSplatHolder.faceRotation(Direction.EAST, 123f);
        Vector3f front = apply(q, new Vector3f(0f, 0f, 1f));
        assertEquals(1f, front.x(), EPS);
        assertEquals(0f, front.y(), EPS);
        assertEquals(0f, front.z(), EPS);
        // 自旋后 up 仍在墙平面内(x=0,保持长度 1)
        Vector3f up = apply(q, new Vector3f(0f, 1f, 0f));
        assertEquals(0f, up.x(), EPS);
        assertEquals(1f, up.length(), EPS);
    }

    @Test
    void displayRotationCancelsVanillaItemFlip() {
        // 原版 ItemDisplayRenderer 渲染物品显示实体时无条件追加 Ry(π) 翻转,
        // displayRotation 必须把它抵消:前脸经"displayRotation ∘ Ry(π)"后仍指向碰撞面法线
        Quaternionf vanillaFlip = new Quaternionf().rotateY((float) Math.PI);
        for (Direction dir : Direction.values()) {
            Quaternionf q = TomatoSplatHolder.displayRotation(dir, 0f);
            Vector3f front = q.transform(vanillaFlip.transform(new Vector3f(0f, 0f, 1f)));
            Vector3f normal = dir.step();
            assertEquals(normal.x(), front.x(), EPS, dir + " x");
            assertEquals(normal.y(), front.y(), EPS, dir + " y");
            assertEquals(normal.z(), front.z(), EPS, dir + " z");
        }
    }

    @Test
    void displayRotationSpinStaysInPlaneAfterFlip() {
        // 抵消翻转后,自旋依然只绕法线转
        Quaternionf vanillaFlip = new Quaternionf().rotateY((float) Math.PI);
        Quaternionf q = TomatoSplatHolder.displayRotation(Direction.NORTH, 77f);
        Vector3f front = q.transform(vanillaFlip.transform(new Vector3f(0f, 0f, 1f)));
        assertEquals(0f, front.x(), EPS);
        assertEquals(0f, front.y(), EPS);
        assertEquals(-1f, front.z(), EPS);
    }

    @Test
    void foldedRotationPreservesTextureAxesAcrossEveryEdge() {
        for (Direction mainFace : Direction.values()) {
            Direction originalRight = TomatoSplatGeometry.surfaceRight(mainFace);
            Direction originalUp = TomatoSplatGeometry.surfaceUp(mainFace);
            for (Direction foldedFace : new Direction[]{
                    originalRight, originalRight.getOpposite(), originalUp, originalUp.getOpposite()}) {
                TomatoSplatGeometry.FaceOrientation mainOrientation =
                        TomatoSplatGeometry.orientationWithRight(mainFace, foldedFace);
                TomatoSplatGeometry.FaceOrientation foldedOrientation =
                        TomatoSplatGeometry.orientationForBasis(
                                foldedFace, mainFace.getOpposite(), mainOrientation.up());

                Quaternionf mainRotation = TomatoSplatHolder.faceRotation(
                        mainFace, mainOrientation.spinDegrees());
                assertDirection(foldedFace, mainRotation.transform(new Vector3f(1, 0, 0)),
                        mainFace + " -> " + foldedFace + " main right");
                assertDirection(mainOrientation.up(), mainRotation.transform(new Vector3f(0, 1, 0)),
                        mainFace + " -> " + foldedFace + " main up");

                Quaternionf foldedRotation = TomatoSplatHolder.faceRotation(
                        foldedFace, foldedOrientation.spinDegrees());
                assertDirection(mainFace.getOpposite(), foldedRotation.transform(new Vector3f(1, 0, 0)),
                        mainFace + " -> " + foldedFace + " right");
                assertDirection(mainOrientation.up(), foldedRotation.transform(new Vector3f(0, 1, 0)),
                        mainFace + " -> " + foldedFace + " up");
                assertDirection(foldedFace, foldedRotation.transform(new Vector3f(0, 0, 1)),
                        mainFace + " -> " + foldedFace + " front");
            }
        }
    }

    @Test
    void fadeIndexStaysFullUntil160() {
        for (int age = 0; age <= TomatoSplatHolder.FULL_TICKS; age++) {
            assertEquals(0, TomatoSplatHolder.fadeIndexAt(age), "age " + age);
        }
    }

    @Test
    void fadeIndexStepsDownDuringLastPhase() {
        // 160~239:按 16 tick 一档逐步加深淡出
        int prev = 0;
        for (int age = TomatoSplatHolder.FULL_TICKS + 1; age < TomatoSplatHolder.TOTAL_TICKS; age++) {
            int idx = TomatoSplatHolder.fadeIndexAt(age);
            assertTrue(idx >= prev, "age " + age);
            assertTrue(idx >= 1 && idx <= 4, "age " + age);
            prev = idx;
        }
        // 各档切换点
        assertEquals(1, TomatoSplatHolder.fadeIndexAt(TomatoSplatHolder.FULL_TICKS + 1));
        assertEquals(4, TomatoSplatHolder.fadeIndexAt(TomatoSplatHolder.TOTAL_TICKS - 1));
        assertEquals(4, TomatoSplatHolder.fadeIndexAt(TomatoSplatHolder.TOTAL_TICKS));
        assertEquals(4, TomatoSplatHolder.fadeIndexAt(TomatoSplatHolder.TOTAL_TICKS + 5));
    }

    private static void assertDirection(Direction expected, Vector3f actual, String message) {
        Vector3f direction = expected.step();
        assertEquals(direction.x(), actual.x(), EPS, message + " x");
        assertEquals(direction.y(), actual.y(), EPS, message + " y");
        assertEquals(direction.z(), actual.z(), EPS, message + " z");
    }
}
