package com.xiaobuIME.material;

import java.io.IOException;

// 仅由宿主的扫描线程首次加载。设置页不依赖本地库。
final class NativeCore {
    static { System.loadLibrary("xiaobu"); }
    private NativeCore() {}

    static native byte[] scan(MaterialFinder source) throws IOException;
    static native int admission(boolean enabled, boolean denied, boolean valid);
    static native int corners(boolean enabled, boolean smart, boolean third, boolean preview, int action, boolean multi);
    static native void resolve(int[] values);
    static native void tint(float[] copy, int rgb, int alpha);
}
