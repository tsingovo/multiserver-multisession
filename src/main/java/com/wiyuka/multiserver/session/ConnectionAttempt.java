package com.wiyuka.multiserver.session;

import net.minecraft.network.ClientConnection;

public interface ConnectionAttempt {
    ClientConnection multiserver$getConnection();
    boolean multiserver$isCancelled();
    void multiserver$cancelSession();
}
