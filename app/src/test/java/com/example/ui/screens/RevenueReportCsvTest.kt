package com.example.ui.screens

import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.TransactionModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RevenueReportCsvTest {

    @Test
    fun `daily and monthly revenue csv include matching transactions and escape cells`() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = calendar.timeInMillis
        val today = transaction("today", now, "Ada, \"Ace\"")
        val thisMonth = transaction("this-month", now - 2 * 24 * 60 * 60 * 1000L)
        val yesterday = transaction("yesterday", now - 24 * 60 * 60 * 1000L)
        calendar.set(Calendar.MONTH, Calendar.FEBRUARY)
        val lastMonth = transaction("last-month", calendar.timeInMillis)
        val transactions = listOf(today, thisMonth, yesterday, lastMonth)

        val daily = buildRevenueCsv(transactions, RevenueReportPeriod.DAILY, now)
        val monthly = buildRevenueCsv(transactions, RevenueReportPeriod.MONTHLY, now)

        assertTrue(daily.contains("\"today\""))
        assertFalse(daily.contains("\"yesterday\""))
        assertTrue(monthly.contains("\"today\""))
        assertTrue(monthly.contains("\"yesterday\""))
        assertFalse(monthly.contains("\"last-month\""))
        assertTrue(daily.contains("\"Ada, \"\"Ace\"\"\""))
        assertTrue(monthly.startsWith("\"Transaction ID\",\"Date\""))
    }

    private fun transaction(id: String, timestamp: Long, userName: String = "Candidate") =
        TransactionModel(
            id = id,
            userId = "user-$id",
            userName = userName,
            planId = "plan-1",
            planName = "Monthly",
            amount = 100.0,
            discountAmount = 10.0,
            paymentMethod = PaymentMethod.UPI,
            status = PaymentStatus.SUCCESS,
            timestamp = timestamp
        )
}
