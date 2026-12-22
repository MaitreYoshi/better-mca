package com.maitreyoshi.mcavie.village;

import net.conczin.mca.server.world.data.Building;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;

public final class BuildingShape {
    private BuildingShape() {
    }

    public interface Holder {
        int[] mcavie$getShape();

        void mcavie$setShape(int[] shape);

        int mcavie$getLayer();

        void mcavie$setLayer(int layer);

        Building.validationResult mcavie$scanShape(Level world);

        long mcavie$getLastScan();
    }

    public static int[] of(Building building) {
        return building instanceof Holder h ? h.mcavie$getShape() : null;
    }

    public static void set(Building building, int[] shape) {
        if (building instanceof Holder h) {
            h.mcavie$setShape(shape);
        }
    }

    public static void setLayer(Building building, int layer) {
        if (building instanceof Holder h) {
            h.mcavie$setLayer(layer);
        }
    }

    public static boolean contains(int[] shape, int x, int z) {
        for (int i = 0; i + 3 < shape.length; i += 4) {
            if (x >= shape[i] && x <= shape[i + 2] && z >= shape[i + 1] && z <= shape[i + 3]) {
                return true;
            }
        }
        return false;
    }

    public static List<long[]> cells(int[] shape) {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        List<long[]> out = new ArrayList<>();
        for (int i = 0; i + 3 < shape.length; i += 4) {
            for (int x = shape[i]; x <= shape[i + 2]; x++) {
                for (int z = shape[i + 1]; z <= shape[i + 3]; z++) {
                    if (seen.add(key(x, z))) {
                        out.add(new long[]{x, z});
                    }
                }
            }
        }
        return out;
    }

    public static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    public static int[] flatten(List<int[]> rects) {
        int[] out = new int[rects.size() * 4];
        for (int i = 0; i < rects.size(); i++) {
            System.arraycopy(rects.get(i), 0, out, i * 4, 4);
        }
        return out;
    }

    public static boolean joins(int[] a, int[] b) {
        boolean xo = a[0] <= b[2] && b[0] <= a[2];
        boolean zo = a[1] <= b[3] && b[1] <= a[3];
        boolean xa = a[0] <= b[2] + 1 && b[0] <= a[2] + 1;
        boolean za = a[1] <= b[3] + 1 && b[1] <= a[3] + 1;
        return (xo && za) || (zo && xa);
    }

    public static boolean joinsAny(List<int[]> rects, int[] r) {
        for (int[] q : rects) {
            if (joins(q, r)) {
                return true;
            }
        }
        return false;
    }
}
