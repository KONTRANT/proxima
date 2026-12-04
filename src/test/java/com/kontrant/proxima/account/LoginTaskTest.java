package com.kontrant.proxima.account;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginTaskTest {
    @Test
    void aCancelledLoginIsNotSaved() {
        AccountManager.LoginTask task = new AccountManager.LoginTask();
        task.cancel();
        AtomicBoolean saved = new AtomicBoolean();
        assertFalse(task.commit(() -> saved.set(true)));
        assertFalse(saved.get());
    }

    @Test
    void aFinishedLoginIsSaved() {
        AccountManager.LoginTask task = new AccountManager.LoginTask();
        AtomicBoolean saved = new AtomicBoolean();
        assertTrue(task.commit(() -> saved.set(true)));
        assertTrue(saved.get());
    }

    @Test
    void cancelWaitsForASaveInProgress() throws Exception {
        AccountManager.LoginTask task = new AccountManager.LoginTask();
        AtomicBoolean cancelReturnedDuringSave = new AtomicBoolean();
        Thread canceller = new Thread(task::cancel);
        task.commit(() -> {
            canceller.start();
            try {
                canceller.join(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            cancelReturnedDuringSave.set(!canceller.isAlive());
        });
        canceller.join();
        assertFalse(cancelReturnedDuringSave.get(), "cancel must not slip in while the account is being saved");
    }
}
