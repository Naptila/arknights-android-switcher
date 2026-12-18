package me.naptila.arkswitch;

import me.naptila.arkswitch.IProgressCallback;

interface ISwitcherService {
    void destroy() = 16777114;

    String inspectStateJson(boolean includeDiskUsage) = 1;

    String switchServerJson(
        String target,
        boolean cleanPartialJunk,
        boolean suspendInactive,
        IProgressCallback callback
    ) = 2;

    String recoverSwapResidueJson(String target) = 3;

    String setSuspendStateJson(String packageName, boolean suspend) = 4;

    String deduplicateResourcesJson(String keepTarget) = 5;
}
