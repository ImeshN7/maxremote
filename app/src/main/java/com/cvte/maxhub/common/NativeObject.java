package com.cvte.maxhub.common;

/** Base class of native-backed objects. Names must match the native library. */
public abstract class NativeObject {
    private long instance;
    private long member;

    protected NativeObject(Object[] args) {
        instance = createNativeInstance(args);
    }

    protected abstract long createNativeInstance(Object[] args);

    protected abstract void releaseNativeInstance();

    public final void release() {
        if (instance != 0) {
            releaseNativeInstance();
            instance = 0;
        }
    }

    @Override
    protected void finalize() throws Throwable {
        super.finalize();
        release();
    }
}
