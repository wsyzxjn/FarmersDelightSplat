package io.ib67.fdsplat.tomato;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import io.ib67.fdsplat.FarmersDelightSplat;
import io.ib67.fdsplat.resource.TomatoSplatModels;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个番茄汁印记:挂在固定世界坐标的 ItemDisplay 虚拟实体。
 *
 * <p>生命周期(以 {@link #onTick()} 计数):
 * <ul>
 *   <li>0 ~ 160 tick:保持完整(尺寸与贴图不变)</li>
 *   <li>160 ~ 240 tick:每 16 tick 换一档半透明贴图,视觉上逐渐淡出</li>
 *   <li>240 tick:{@link #destroy()} 删除视觉对象并释放资源</li>
 * </ul>
 *
 * <p>贴图模型:模型文件里是一片以模型中心 (8,8,8) 为原点的 1×1 平面(前后双面),
 * 前脸朝模型 +Z,显示原点即印记中心;通过 {@code right_rotation} 把 +Z 旋转到碰撞面
 * 法线,并用随机自旋让每个印记在面内旋转 0~360°。模型/贴图经服务器资源包发给原版客户端,
 * 不需要注册任何物品——ItemStack 直接挂原版 {@link DataComponents#ITEM_MODEL}。
 */
public class TomatoSplatHolder extends ElementHolder {
    /** 保持完整的时长 */
    public static final int FULL_TICKS = 160;
    /** 总寿命 */
    public static final int TOTAL_TICKS = 240;
    /** 印记离开方块表面的距离,避免 z-fighting */
    public static final double SURFACE_OFFSET = 1.0 / 1024.0;
    /** 淡出阶段每档贴图的持续时间 */
    public static final int FADE_STEP_TICKS = 16;

    private static final float BASE_SCALE = 0.6f;
    private static final float SCALE_RANDOM_RANGE = 0.15f;
    private final List<DisplayPart> displays;
    private int age;
    private int currentFadeIndex;

    public TomatoSplatHolder(Direction face, float scale, float spinDegrees) {
        this(List.of(new Part(face, scale, spinDegrees, null, Vec3.ZERO)));
    }

    /** 一个逻辑污渍可以包含一个平面部分,也可以包含折角两部分。 */
    TomatoSplatHolder(List<Part> parts) {
        this.displays = new ArrayList<>(parts.size());
        for (Part part : parts) {
            ItemDisplayElement display = new ItemDisplayElement();
            display.setItemDisplayContext(ItemDisplayContext.FIXED);
            display.setOffset(part.offset());
            display.setScale(new Vector3f(part.scale(), part.scale(), part.scale()));
            display.setRightRotation(displayRotation(part.face(), part.spinDegrees()));
            displays.add(new DisplayPart(display, part.modelVariant()));
            addElement(display);
        }
        setModel(TomatoSplatModels.fadeModel(0));
    }

    /** 生成一次随机尺寸;定位代码会再按实际命中表面缩小。 */
    static float randomScale(RandomSource random) {
        return BASE_SCALE + (random.nextFloat() - 0.5f) * SCALE_RANDOM_RANGE;
    }

    private void setModel(String fadeModel) {
        for (DisplayPart part : displays) {
            ItemStack stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL,
                    Identifier.fromNamespaceAndPath(FarmersDelightSplat.ASSET_NAMESPACE,
                            TomatoSplatModels.modelPath(fadeModel, part.modelVariant())));
            part.display().setItem(stack);
        }
    }

    @Override
    protected void onTick() {
        super.onTick();
        age++;
        if (age >= TOTAL_TICKS) {
            destroy();
            return;
        }
        // 淡出:按 tick 段切换半透明贴图档位
        int fadeIndex = fadeIndexAt(age);
        if (fadeIndex != currentFadeIndex) {
            currentFadeIndex = fadeIndex;
            setModel(TomatoSplatModels.fadeModel(fadeIndex));
        }
    }

    /** 当前应使用的淡出贴图档位(0 = 完整贴图,最后阶段为最淡档) */
    static int fadeIndexAt(int age) {
        if (age <= FULL_TICKS) {
            return 0;
        }
        if (age >= TOTAL_TICKS) {
            return TomatoSplatModels.fadeModelCount() - 1;
        }
        return Math.min(TomatoSplatModels.fadeModelCount() - 1,
                (age - FULL_TICKS - 1) / FADE_STEP_TICKS + 1);
    }

    /**
     * 计算显示朝向:模型前脸(+Z)旋转到碰撞面法线,再绕模型 +Z 附加随机自旋。
     *
     * <p>Transformation 的应用顺序是 T·R_left·S·R_right,模型先被 right_rotation
     * 旋转,因此:先做面内自旋(绕 +Z),再做 +Z→法线 的旋转,即
     * {@code q = faceQ * spinQ}。
     */
    static Quaternionf faceRotation(Direction face, float spinDegrees) {
        // 显式查表旋转(等价于 rotateTo(+Z, normal),避免依赖 JOML rotateTo 的数值行为)
        Quaternionf faceQ = switch (face) {
            case EAST -> new Quaternionf().rotateY((float) Math.PI / 2);
            case WEST -> new Quaternionf().rotateY((float) -Math.PI / 2);
            case SOUTH -> new Quaternionf();
            case NORTH -> new Quaternionf().rotateY((float) Math.PI);
            case UP -> new Quaternionf().rotateX((float) -Math.PI / 2);
            case DOWN -> new Quaternionf().rotateX((float) Math.PI / 2);
        };
        Quaternionf spinQ = new Quaternionf().rotateZ((float) Math.toRadians(spinDegrees));
        return faceQ.mul(spinQ);
    }

    /**
     * 实际交给显示实体的旋转:{@link #faceRotation} 的结果再右乘一个绕 Y 轴 180°。
     *
     * <p>原版 {@code ItemDisplayRenderer} 在渲染任何物品显示实体时都会无条件追加一次
     * {@code Axis.YP.rotation(π)}(模拟展示框的翻转),即最终有效旋转为
     * {@code rightRotation · Ry(π)}。预先右乘其逆(自身)把这次翻转抵消掉,
     * 使 {@link #faceRotation} 的朝向语义生效:玩家看到的是模型的前脸(south 面),
     * 贴图顶=模型 +Y、贴图右=模型 +X 经 faceQ 旋转后的方向。
     */
    static Quaternionf displayRotation(Direction face, float spinDegrees) {
        return faceRotation(face, spinDegrees).mul(new Quaternionf().rotateY((float) Math.PI));
    }

    record Part(Direction face, float scale, float spinDegrees, String modelVariant, Vec3 offset) {
    }

    private record DisplayPart(ItemDisplayElement display, String modelVariant) {
    }
}
