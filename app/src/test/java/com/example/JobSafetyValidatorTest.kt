package com.example

import com.example.data.JobPosting
import com.example.data.JobSafetyValidator
import com.example.data.JobStatus
import com.example.data.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JobSafetyValidatorTest {

    @Test
    fun normalizePhone_formatsIndianTenDigitNumbers() {
        assertEquals("919876543210", PhoneUtils.normalizePhone("9876543210"))
        assertEquals("919876543210", PhoneUtils.normalizePhone("+91 98765-43210"))
        assertEquals("", PhoneUtils.normalizePhone("12345"))
    }

    @Test
    fun isDuplicateJob_blocksMatchingActiveJob_allowsRejectedResubmission() {
        val existing = listOf(
            JobPosting(
                id = "j1",
                title = "Packing Executive",
                company = "Mumbai Logistics Hub",
                location = "Malad, Mumbai",
                status = JobStatus.VERIFIED.value,
            ),
            JobPosting(
                id = "j2",
                title = "Driver",
                company = "Quick Fleet",
                location = "Pune",
                status = JobStatus.REJECTED.value,
            ),
        )

        assertTrue(
            JobSafetyValidator.isDuplicateJob(
                title = "  packing   executive ",
                company = "mumbai logistics hub",
                location = "Malad, Mumbai",
                existingJobs = existing,
            )
        )
        assertFalse(
            JobSafetyValidator.isDuplicateJob(
                title = "Driver",
                company = "Quick Fleet",
                location = "Pune",
                existingJobs = existing,
            )
        )
    }

    @Test
    fun findSuspiciousKeywords_catchesAdvanceFeePhrases() {
        val hits = JobSafetyValidator.findSuspiciousKeywords(
            title = "Home Packing Work",
            company = "Fast Cash",
            description = "Small registration fee and refundable deposit mandatory.",
        )
        assertTrue(hits.contains("registration fee"))
        assertTrue(hits.contains("refundable deposit"))

        val cleanHits = JobSafetyValidator.findSuspiciousKeywords(
            title = "Warehouse Executive",
            company = "Mumbai Logistics Hub",
            description = "Day shift order packing and dispatch coordination.",
        )
        assertTrue(cleanHits.isEmpty())
    }
}
