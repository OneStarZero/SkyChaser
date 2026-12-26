package com.sky.chaser.nativebridge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class NativeVision {
    private NativeVision() {}

    public static float computeRegionLuma(int[] pixels, int width, int height,
                                          int left, int top, int right, int bottom) {
        if (pixels == null || pixels.length == 0 || width <= 0 || height <= 0) return 0f;
        left = Math.max(0, left);
        top = Math.max(0, top);
        right = Math.min(width, right);
        bottom = Math.min(height, bottom);
        double sum = 0;
        long cnt = 0;
        for (int y = top; y < bottom; y++) {
            int row = y * width;
            for (int x = left; x < right; x++) {
                int idx = row + x;
                if (idx < 0 || idx >= pixels.length) continue;
                int c = pixels[idx];
                int r = (c >> 16) & 0xFF;
                int g = (c >> 8) & 0xFF;
                int b = c & 0xFF;
                sum += (r * 299 + g * 587 + b * 114) / 1000.0;
                cnt++;
            }
        }
        return cnt > 0 ? (float) (sum / cnt) : 0f;
    }

    public static int[] nmsIndices(float[] boxes, float[] scores, int count, float iouThreshold) {
        if (boxes == null || scores == null || count <= 0) return new int[0];
        Integer[] order = new Integer[count];
        for (int i = 0; i < count; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Float.compare(scores[b], scores[a]));

        boolean[] removed = new boolean[count];
        List<Integer> keep = new ArrayList<>();
        for (int i : order) {
            if (removed[i]) continue;
            keep.add(i);
            for (int j : order) {
                if (j == i || removed[j]) continue;
                if (iou(boxes, i, j) > iouThreshold) removed[j] = true;
            }
        }
        int[] result = new int[keep.size()];
        for (int k = 0; k < keep.size(); k++) result[k] = keep.get(k);
        return result;
    }

    private static float iou(float[] boxes, int a, int b) {
        float ax1 = boxes[a * 4], ay1 = boxes[a * 4 + 1], ax2 = boxes[a * 4 + 2], ay2 = boxes[a * 4 + 3];
        float bx1 = boxes[b * 4], by1 = boxes[b * 4 + 1], bx2 = boxes[b * 4 + 2], by2 = boxes[b * 4 + 3];
        float ix1 = Math.max(ax1, bx1), iy1 = Math.max(ay1, by1);
        float ix2 = Math.min(ax2, bx2), iy2 = Math.min(ay2, by2);
        float inter = Math.max(0f, ix2 - ix1) * Math.max(0f, iy2 - iy1);
        float ua = (ax2 - ax1) * (ay2 - ay1) + (bx2 - bx1) * (by2 - by1) - inter;
        return ua > 0 ? inter / ua : 0f;
    }
}