package com.wiyuka.multiserver.test.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.wiyuka.multiserver.session.ServerSession;
import com.wiyuka.multiserver.session.SessionManager;
import com.wiyuka.multiserver.test.PerfStats;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = SessionManager.class, remap = false)
abstract class SessionTimingMixin {
    @WrapMethod(method = "inSession")
    private void multiserver$timeSession(ServerSession session, Runnable action, Operation<Void> original) {
        long start = System.nanoTime();
        try {
            original.call(session, action);
        } finally {
            PerfStats.session(session, System.nanoTime() - start);
        }
    }
}
