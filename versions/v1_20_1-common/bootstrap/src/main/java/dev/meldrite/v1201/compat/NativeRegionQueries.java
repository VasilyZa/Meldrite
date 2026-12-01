package dev.meldrite.v1201.compat;

import java.util.Objects;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/** Native spatial queries shared by live worlds and callback-owned generation views. */
public final class NativeRegionQueries {
    private NativeRegionQueries() {}

    public static boolean lineOfSightExists(BlockGetter access, World world, Location from, Location to) {
        Objects.requireNonNull(from, "from").checkFinite();
        Objects.requireNonNull(to, "to").checkFinite();
        if (from.getWorld() != world || to.getWorld() != world) {
            throw new IllegalArgumentException("Sight locations must be in this world");
        }
        Vec3 start = new Vec3(from.getX(), from.getY(), from.getZ());
        Vec3 end = new Vec3(to.getX(), to.getY(), to.getZ());
        return access.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, null)).getType() == HitResult.Type.MISS;
    }

    public static boolean hasCollisionsIn(CollisionGetter access, BoundingBox box) {
        Objects.requireNonNull(box, "box");
        if (!Double.isFinite(box.getMinX()) || !Double.isFinite(box.getMinY()) || !Double.isFinite(box.getMinZ())
                || !Double.isFinite(box.getMaxX()) || !Double.isFinite(box.getMaxY()) || !Double.isFinite(box.getMaxZ())) {
            throw new IllegalArgumentException("Collision bounds must be finite");
        }
        AABB bounds = new AABB(box.getMinX(), box.getMinY(), box.getMinZ(),
                box.getMaxX(), box.getMaxY(), box.getMaxZ());
        // Native collision readers use existing chunks and include protruding neighbour shapes.
        if (!access.noCollision(bounds)) return true;
        return Shapes.joinIsNotEmpty(access.getWorldBorder().getCollisionShape(), Shapes.create(bounds), BooleanOp.AND);
    }
}
