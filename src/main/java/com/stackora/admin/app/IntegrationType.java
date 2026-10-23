package com.stackora.admin.app;

public enum IntegrationType {
    /** App page is embedded in an iframe and talks to the host through window.postMessage. */
    IFRAME,
    /** App is a Native Federation remote; {@code url} points at its remoteEntry.json. */
    NATIVE_FEDERATION
}
