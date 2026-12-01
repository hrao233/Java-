package edu.files;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class WindowsShellMenuTest {
    @Test
    void cancellationBeforeLaunchRejectsTheHelperAndItsCommand() {
        var session = new WindowsShellMenu.Session();
        assertTrue(session.cancel());
        assertFalse(session.register(null));
        assertFalse(session.authorize());
    }

    @Test
    void cancellationAndAuthorizationHaveExactlyOneWinner() throws Exception {
        for (int iteration = 0; iteration < 12; iteration++) {
            var session = new WindowsShellMenu.Session();
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            var helper = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                    WaitingHelper.class.getName()).start();
            try {
                assertTrue(session.register(helper));
                var barrier = new CyclicBarrier(2);
                var approval = new FutureTask<>(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return session.authorize();
                });
                Thread.startVirtualThread(approval);
                barrier.await(5, TimeUnit.SECONDS);
                boolean cancelled = session.cancel();
                assertNotEquals(cancelled, approval.get(5, TimeUnit.SECONDS));
                if (cancelled) {
                    assertTrue(helper.waitFor(5, TimeUnit.SECONDS));
                } else {
                    assertTrue(helper.isAlive());
                }
                assertFalse(session.authorize());
            } finally {
                helper.destroyForcibly();
            }
        }
    }

    public static class WaitingHelper {
        public static void main(String[] args) throws Exception {
            System.in.read();
        }
    }
}
