package com.wiyuka.multiserver.session;

public interface ConnectionAttempt {
    boolean multiserver$isCancelled();
    void multiserver$cancelSession();
}
