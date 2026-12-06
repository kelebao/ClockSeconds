package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

import org.junit.Test;

/** vc614: layered activation verdict must not misreport a running module as inactive. */
public class ActivationVerdictTest {

    private static final long NOW = 1_000_000_000L;
    /** 本机 1 小时前开机。 */
    private static final long BOOT = NOW - 3_600_000L;

    private static int verdict(boolean pong, String hb) {
        return ClockSecondsConfig.activationVerdict(pong, hb, NOW, BOOT, 614, "1.6.34");
    }

    @Test
    public void pongArrivesActivated() {
        assertEquals(0, verdict(true, (NOW - 1_000) + "|1.6.34|614"));
    }

    @Test
    public void pongMissingButHeartbeatFromThisBootMeansInjected() {
        assertEquals(2, verdict(false, (NOW - 5_000) + "|1.6.34|614"));
    }

    @Test
    public void pongMissingAndNoHeartbeatMeansNeverInjected() {
        assertEquals(1, verdict(false, ""));
    }

    @Test
    public void heartbeatFromBeforeBootMeansNotInjectedThisBoot() {
        assertEquals(1, verdict(false, (BOOT - 60_000) + "|1.6.34|614"));
    }

    @Test
    public void heartbeatVersionMismatchMeansOldCodeStillRunning() {
        assertEquals(3, verdict(false, (NOW - 5_000) + "|1.6.33|613"));
    }

    @Test
    public void messagesCoverAllVerdicts() {
        for (int v = 0; v <= 3; v++) {
            String msg = ClockSecondsConfig.activationMessage(v);
            assertTrue(msg != null && !msg.isEmpty());
        }
        assertTrue(ClockSecondsConfig.activationMessage(3).contains("重启 SystemUI"));
        assertTrue(ClockSecondsConfig.activationMessage(1).contains("临时 root"));
        assertTrue(ClockSecondsConfig.activationMessage(2).contains("心跳已确认"));
    }
}
