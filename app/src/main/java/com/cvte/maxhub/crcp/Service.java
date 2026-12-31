package com.cvte.maxhub.crcp;

import com.cvte.maxhub.common.NativeObject;

public abstract class Service extends NativeObject {
    public Service(Object[] args) { super(args); }
    public abstract String getId();
}
