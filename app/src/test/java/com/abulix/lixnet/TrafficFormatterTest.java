package com.abulix.lixnet;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrafficFormatterTest {
    @Test public void unsupportedIsClear() {
        assertEquals("نامشخص", TrafficFormatter.bytes(-1));
    }
    @Test public void smallValuesUseByteUnit() {
        assertTrue(TrafficFormatter.bytes(512).contains("بایت"));
    }
    @Test public void kibibyteValuesUseKilobyteUnit() {
        assertTrue(TrafficFormatter.bytes(1024).contains("کیلوبایت"));
    }
}
