package com.ipoledger.app
import org.junit.Assert.assertEquals
import org.junit.Test
class MoneyFormatTest {
    @Test fun indianGroupingAndPaise() { assertEquals("₹1,00,000.00",currency("100000"));assertEquals("₹8,75,000.10",currency("875000.10")) }
    @Test fun negativeAndUnknown() { assertEquals("−₹12,450.25",currency("-12450.25"));assertEquals("—",currency("")) }
}
