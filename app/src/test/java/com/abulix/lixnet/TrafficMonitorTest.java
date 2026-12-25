package com.abulix.lixnet;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class TrafficMonitorTest {
    @Test public void countsOnlyWhileRunning() {
        TrafficMonitor m = new TrafficMonitor(10, 20);
        m.sample(500, 500, 100);
        assertEquals(10, m.rx());
        m.start(1000, 2000, 0);
        m.sample(3000, 2500, 2000);
        assertEquals(2010, m.rx());
        assertEquals(520, m.tx());
        assertEquals(1000, m.rxSpeed());
        m.stop();
        m.sample(9000, 9000, 3000);
        assertEquals(2010, m.rx());
        assertEquals(0, m.rxSpeed());
    }
}
